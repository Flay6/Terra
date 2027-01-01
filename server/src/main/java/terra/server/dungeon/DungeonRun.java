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

    private static final long STREAM_ENEMIES = 30;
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
    private int leavingPlayer;

    public DungeonRun(Dungeon dungeon, Battle battle, GameData data, int players, long seed, int startTick) {
        this.dungeon = dungeon;
        this.map = dungeon.map();
        this.battle = battle;
        this.data = data;
        this.startTick = startTick;
        SplitMix64 random = SplitMix64.stream(seed, STREAM_ENEMIES);
        Balancing balancing = new Balancing(data.balancing());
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
                use(player);
            }
        }
        guards.forEach((room, group) -> {
            if (group.isDefeated()) {
                finish(room);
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

    public int seconds(int tick) {
        return (tick - startTick) / GameConstants.TICKS_PER_SECOND;
    }

    public int chestsOpenedBy(int playerId) {
        return openedChests.getOrDefault(playerId, Set.of()).size();
    }

    public int chestCount() {
        return (int) dungeon.rooms().stream().filter(room -> room.type() == RoomType.TREASURE).count();
    }

    private void use(ServerPlayer player) {
        Tile tile = Usable.near(map, player.state().x(), player.state().y());
        if (tile == null) {
            return;
        }
        switch (map.get(tile.x(), tile.y())) {
            case CHEST -> openChest(player, tile);
            case RUNE_OFF, RUNE_ON -> touchRune(tile);
            case PORTAL -> leavingPlayer = player.id();
            default -> throw new IllegalStateException("Nicht benutzbar: " + tile);
        }
    }

    /** Jeder öffnet seine eigene Truhe, für die anderen bleibt sie zu. Gegenstände folgen mit der Beute. */
    private void openChest(ServerPlayer player, Tile tile) {
        if (openedChests.computeIfAbsent(player.id(), id -> new HashSet<>()).add(tile)) {
            player.refresh(data.player());
            changes.add(new Change(player.id(), new Message.TileChanged(tile.x(), tile.y(), TileType.CHEST_OPEN)));
        }
    }

    private void touchRune(Tile tile) {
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
                finish(room);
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

    private void finish(Room room) {
        if (!finished.add(room)) {
            return;
        }
        room.gates().forEach(gate -> change(gate, TileType.PATH));
        if (room.type().isGoal()) {
            room.objects().forEach(exit -> change(exit, TileType.PORTAL));
        }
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
            points.add(new float[] {(tile.x() + 0.5f) * GameConstants.TILE_SIZE,
                (tile.y() + 0.5f) * GameConstants.TILE_SIZE});
        }
        return points;
    }
}
