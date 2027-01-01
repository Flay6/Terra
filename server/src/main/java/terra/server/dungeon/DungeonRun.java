package terra.server.dungeon;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import terra.server.combat.Battle;
import terra.server.combat.EnemyGroup;
import terra.server.entity.ServerPlayer;
import terra.shared.base.Resources;
import terra.shared.combat.Balancing;
import terra.shared.core.GameConstants;
import terra.shared.core.SplitMix64;
import terra.shared.data.DungeonConfig;
import terra.shared.data.GameData;
import terra.shared.dungeon.Dungeon;
import terra.shared.dungeon.Room;
import terra.shared.dungeon.RoomType;
import terra.shared.dungeon.RunePuzzle;
import terra.shared.dungeon.TrapCycle;
import terra.shared.dungeon.Usable;
import terra.shared.net.Message;
import terra.shared.world.NodeType;
import terra.shared.world.Pathfinder.Tile;
import terra.shared.world.TileMap;
import terra.shared.world.TileType;

/** Ablauf in einem Dungeon: Gegner je Raum, Tore, Stacheln, Runen, Truhen und der Ausgang. */
public final class DungeonRun {
    /** Geändertes Tile. {@code playerId} 0 heißt für alle, sonst sieht es nur dieser Spieler. */
    public record Change(int playerId, Message.TileChanged tile) {
    }

    /** Beute mit den Spielern, die davon erfahren. */
    public record Drop(List<Integer> playerIds, Message.Loot message) {
    }

    private static final long STREAM_ENEMIES = 30;
    private static final long STREAM_LOOT = 31;
    /** So viele Tiles bleiben zwischen Gegnern und Raumrand frei. */
    private static final int SPAWN_MARGIN = 2;

    private final Dungeon dungeon;
    private final TileMap map;
    private final Battle battle;
    private final GameData data;
    private final int startTick;
    private final Map<Room, EnemyGroup> guards = new HashMap<>();
    private final Set<Room> finished = new HashSet<>();
    private final Map<Integer, Set<Tile>> openedChests = new HashMap<>();
    private final List<Change> changes = new ArrayList<>();
    private final LootTable table;
    private final List<Drop> drops = new ArrayList<>();
    private final Map<Integer, Long> gold = new HashMap<>();
    private Resources haul = Resources.NONE;
    private int leavingPlayer;

    /** @param portalLevel Ausbaustufe des Portals, bestimmt die Menge der Rohstoffe */
    public DungeonRun(Dungeon dungeon, Battle battle, GameData data, int players, int portalLevel, long seed,
                      int startTick) {
        this.dungeon = dungeon;
        this.map = dungeon.map();
        this.battle = battle;
        this.data = data;
        this.startTick = startTick;
        this.table = new LootTable(data, dungeon.level(), dungeon.type(), portalLevel,
                SplitMix64.stream(seed, STREAM_LOOT));
        SplitMix64 random = SplitMix64.stream(seed, STREAM_ENEMIES);
        Balancing balancing = new Balancing(data);
        DungeonConfig config = data.dungeon();
        boolean elite = dungeon.type() == NodeType.ELITE;
        for (Room room : dungeon.rooms()) {
            if (room.type().hasEnemies()) {
                int base = config.enemies(dungeon.level()) + (room.type().isGoal() ? config.goalExtraEnemies() : 0)
                        + (elite ? config.eliteExtraEnemies() : 0);
                double toughness = switch (room.type()) {
                    case GOAL -> config.goalHealth();
                    case BOSS -> config.bossHealth();
                    default -> 1;
                };
                guards.put(room, battle.addGroup(spawnPoints(room, balancing.groupSize(base, players), random),
                        elite ? toughness * config.eliteHealth() : toughness));
            }
        }
    }

    public Dungeon dungeon() {
        return dungeon;
    }

    /** Nach dem Kampf des Ticks aufrufen. */
    public void tick(int tick, List<ServerPlayer> players) {
        for (ServerPlayer player : players) {
            TileType under = map.at(player.state().x(), player.state().y());
            if (under != null && under.isSpikes()
                    && TrapCycle.phase(data.dungeon(), under, tick) == TrapCycle.Phase.ACTIVE) {
                battle.trap(player, data.dungeon().trapDamage());
            }
            if (player.takeUse() && !battle.canHelp(player)) {
                use(player, players);
            }
        }
        for (float[] place : battle.drainFallen()) {
            drop(place[0], place[1], table.killGold(), table.killResources(), players);
        }
        guards.forEach((room, group) -> {
            if (group.isDefeated()) {
                finish(room, players);
            }
        });
    }

    /** Der Zielraum ist geschafft. */
    public boolean isCompleted() {
        return finished.contains(dungeon.goal());
    }

    /** Spieler, der seit dem letzten Aufruf ein Portal benutzt hat, sonst 0. */
    public int takeLeavingPlayer() {
        int id = leavingPlayer;
        leavingPlayer = 0;
        return id;
    }

    public List<Change> drainChanges() {
        List<Change> result = List.copyOf(changes);
        changes.clear();
        return result;
    }

    /** Alle bisher gesammelten Rohstoffe der Gruppe. */
    public Resources haul() {
        return haul;
    }

    /** Gold, das dieser Spieler hier bisher bekommen hat. */
    public long goldOf(int playerId) {
        return gold.getOrDefault(playerId, 0L);
    }

    /** Beute seit dem letzten Aufruf. */
    public List<Drop> drainDrops() {
        List<Drop> result = List.copyOf(drops);
        drops.clear();
        return result;
    }

    public int seconds(int tick) {
        return (tick - startTick) / GameConstants.TICKS_PER_SECOND;
    }

    public int chestsOpenedBy(int playerId) {
        return openedChests.getOrDefault(playerId, Set.of()).size();
    }

    public int chestCount() {
        return (int) dungeon.rooms().stream().filter(room -> room.type() == RoomType.TREASURE).count();
    }

    private void use(ServerPlayer player, List<ServerPlayer> players) {
        Tile tile = Usable.near(map, player.state().x(), player.state().y());
        if (tile == null) {
            return;
        }
        switch (map.get(tile.x(), tile.y())) {
            case CHEST -> openChest(player, tile, players);
            case RUNE_OFF, RUNE_ON -> touchRune(tile, players);
            case PORTAL -> leavingPlayer = player.id();
            default -> throw new IllegalStateException("Nicht benutzbar: " + tile);
        }
    }

    /**
     * Jeder öffnet seine eigene Truhe, für die anderen bleibt sie zu. Das Gold darin gehört ihm allein,
     * Rohstoffe für alle gibt es nur beim ersten Öffnen.
     */
    private void openChest(ServerPlayer player, Tile tile, List<ServerPlayer> players) {
        boolean first = openedChests.values().stream().noneMatch(opened -> opened.contains(tile));
        if (openedChests.computeIfAbsent(player.id(), id -> new HashSet<>()).add(tile)) {
            player.refresh(data.player());
            drop(center(tile.x()), center(tile.y()), table.chestGold(), Resources.NONE, List.of(player));
            if (first) {
                drop(center(tile.x()), center(tile.y()), 0, table.chestResources(), players);
            }
            changes.add(new Change(player.id(), new Message.TileChanged(tile.x(), tile.y(), TileType.CHEST_OPEN)));
        }
    }

    private void touchRune(Tile tile, List<ServerPlayer> players) {
        for (Room room : dungeon.rooms()) {
            int index = room.type() == RoomType.PUZZLE ? room.objects().indexOf(tile) : -1;
            if (index < 0 || finished.contains(room)) {
                continue;
            }
            List<Tile> runes = room.objects();
            int before = state(runes);
            int after = RunePuzzle.touch(before, runes.size(), index);
            for (int i = 0; i < runes.size(); i++) {
                if (((before ^ after) >> i & 1) == 1) {
                    change(runes.get(i), (after >> i & 1) == 1 ? TileType.RUNE_ON : TileType.RUNE_OFF);
                }
            }
            if (RunePuzzle.isSolved(after, runes.size())) {
                finish(room, players);
            }
        }
    }

    private int state(List<Tile> runes) {
        int state = 0;
        for (int i = 0; i < runes.size(); i++) {
            state |= map.get(runes.get(i).x(), runes.get(i).y()) == TileType.RUNE_ON ? 1 << i : 0;
        }
        return state;
    }

    private void finish(Room room, List<ServerPlayer> players) {
        if (!finished.add(room)) {
            return;
        }
        room.gates().forEach(gate -> change(gate, TileType.PATH));
        if (room.type().isGoal()) {
            room.objects().forEach(exit -> change(exit, TileType.PORTAL));
            Tile exit = room.objects().getFirst();
            drop(center(exit.x()), center(exit.y()), table.goalGold(),
                    table.goalResources(dungeon.type() == NodeType.BOSS), players);
        }
    }

    /** Gold bekommt jeder der Spieler in voller Höhe, Rohstoffe kommen in den gemeinsamen Fund. */
    private void drop(float x, float y, long amount, Resources resources, List<ServerPlayer> players) {
        if (amount == 0 && resources.isEmpty()) {
            return;
        }
        for (ServerPlayer player : players) {
            player.addGold(amount);
            gold.merge(player.id(), amount, Long::sum);
        }
        haul = haul.plus(resources);
        drops.add(new Drop(players.stream().map(ServerPlayer::id).toList(),
                new Message.Loot(x, y, amount, resources)));
    }

    private static float center(int tile) {
        return (tile + 0.5f) * GameConstants.TILE_SIZE;
    }

    private void change(Tile tile, TileType type) {
        map.set(tile.x(), tile.y(), type);
        changes.add(new Change(0, new Message.TileChanged(tile.x(), tile.y(), type)));
    }

    private List<float[]> spawnPoints(Room room, int count, SplitMix64 random) {
        List<Tile> free = new ArrayList<>();
        for (int y = room.bottom() + SPAWN_MARGIN; y < room.bottom() + room.height() - SPAWN_MARGIN; y++) {
            for (int x = room.left() + SPAWN_MARGIN; x < room.left() + room.width() - SPAWN_MARGIN; x++) {
                if (!map.isSolid(x, y)) {
                    free.add(new Tile(x, y));
                }
            }
        }
        List<float[]> points = new ArrayList<>();
        while (points.size() < count && !free.isEmpty()) {
            Tile tile = free.remove(random.nextInt(free.size()));
            points.add(new float[] {center(tile.x()), center(tile.y())});
        }
        return points;
    }
}
