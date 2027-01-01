package terra.client.core;

import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import terra.client.net.GameClient;
import terra.client.net.GameClient.RemoteEnemy;
import terra.client.net.GameClient.RemotePlayer;
import terra.shared.core.Angles;
import terra.shared.core.GameConstants;
import terra.shared.core.SplitMix64;
import terra.shared.data.EnemyConfig;
import terra.shared.data.GameData;
import terra.shared.dungeon.Dungeon;
import terra.shared.dungeon.Room;
import terra.shared.dungeon.RoomType;
import terra.shared.dungeon.RunePuzzle;
import terra.shared.dungeon.TrapCycle;
import terra.shared.entity.EnemyAction;
import terra.shared.entity.InputButtons;
import terra.shared.entity.PlayerInput;
import terra.shared.entity.PlayerState;
import terra.shared.world.MapNode;
import terra.shared.world.Pathfinder;
import terra.shared.world.Pathfinder.Tile;
import terra.shared.world.TestMapGenerator;
import terra.shared.world.TileMap;
import terra.shared.world.TileType;

/**
 * Spielt selbstständig: sucht Gegner, kämpft abwechselnd mit allen Waffen, weicht aus und schafft auf Wunsch
 * ganze Dungeons. Für Messungen und für Tests mit mehreren Clients, sendet wie ein Mensch nur Eingaben.
 */
public final class DemoPlayer {
    private static final int FIGHT_DISTANCE = 230;
    private static final int WEAPON_TICKS = 420;
    private static final int SPECIAL_TICKS = 150;
    private static final int REPATH_TICKS = 30;
    private static final int USE_TICKS = 20;
    private static final int SAFE_DISTANCE = 110;
    /** So viele Tiles durchsucht der Weg zu einem Gegner im Dungeon höchstens. */
    private static final int MAX_SEARCH_TILES = 500;
    private static final int STEER_TOLERANCE = 2;

    private final GameClient client;
    private final GameData data;
    private final SplitMix64 random;
    private Pathfinder pathfinder;
    private Deque<Tile> path = new ArrayDeque<>();
    private int ticks;
    private int nextPathTick;
    /** 0 = in der Basis bleiben und dort kämpfen. */
    private final int dungeonLevel;
    private int visit;
    private final Set<Room> visited = new HashSet<>();

    public DemoPlayer(GameClient client, GameData data, long seed) {
        this(client, data, seed, 0);
    }

    /** @param dungeonLevel bricht immer wieder zum untersten Knoten auf diesem Level auf */
    public DemoPlayer(GameClient client, GameData data, long seed, int dungeonLevel) {
        this.dungeonLevel = dungeonLevel;
        this.client = client;
        this.data = data;
        this.random = new SplitMix64(seed);
    }

    public PlayerInput next() {
        ticks++;
        if (client.status() != GameClient.Status.PLAYING) {
            return PlayerInput.NONE;
        }
        if (visit != client.visit()) {
            visit = client.visit();
            pathfinder = null;
            path = new ArrayDeque<>();
            nextPathTick = 0;
            visited.clear();
        }
        client.answer(true);
        PlayerState self = client.prediction().state();
        int weapon = ticks / WEAPON_TICKS % data.weapons().size();
        RemoteEnemy enemy = client.enemies(0).stream().min(Comparator.comparingDouble(other -> distance(self, other)))
                .filter(other -> distance(self, other) < FIGHT_DISTANCE).orElse(null);
        RemotePlayer downed = client.others(0).stream().filter(other -> other.state().isDowned()).findFirst()
                .orElse(null);
        if (downed != null && (enemy == null || distance(self, enemy) > SAFE_DISTANCE)) {
            return new PlayerInput(goTo(self, tile(downed.state().x()), tile(downed.state().y()))
                    | InputButtons.INTERACT, 0, weapon, 0);
        }
        if (enemy != null && client.dungeon() != null && !isReachable(self, enemy)) {
            enemy = null;
        }
        if (enemy == null) {
            return new PlayerInput(travel(self), 0, weapon, 0);
        }
        return new PlayerInput(fight(self, enemy, weapon),
                Angles.of(enemy.state().x() - self.x(), enemy.state().y() - self.y()), weapon, 0);
    }

    private int fight(PlayerState self, RemoteEnemy enemy, int weapon) {
        EnemyConfig config = data.enemies().get(enemy.state().type());
        boolean melee = data.weapons().get(weapon).attack().isMelee();
        double distance = distance(self, enemy);
        boolean danger = enemy.state().action() == EnemyAction.WINDUP && distance < config.reach() + 12
                && enemy.actionTicks() > config.windupTicks() - 9;
        if (danger) {
            return steer(self, 2 * self.x() - enemy.state().x(), 2 * self.y() - enemy.state().y())
                    | InputButtons.DODGE;
        }
        int buttons = 0;
        if (distance > (melee ? 30 : 130)) {
            buttons |= follow(self, tile(enemy.state().x()), tile(enemy.state().y()));
        } else if (!melee && distance < 70) {
            buttons |= steer(self, 2 * self.x() - enemy.state().x(), 2 * self.y() - enemy.state().y());
        }
        if (distance < (melee ? 40 : 190)) {
            buttons |= ticks % SPECIAL_TICKS < 10 ? InputButtons.SPECIAL : InputButtons.ATTACK;
        }
        return buttons;
    }

    private int travel(PlayerState self) {
        if (client.dungeon() != null) {
            return explore(self, client.dungeon());
        }
        if (dungeonLevel == 0 || client.progress().activeNode() != MapNode.BASE) {
            return wander(self);
        }
        TileMap map = client.map();
        if (client.isAtPortal()) {
            if (ticks % USE_TICKS == 0 && !client.readyCheck().isRunning()) {
                client.requestDungeon(client.worldMap().nodes(dungeonLevel).getFirst().id());
            }
            return 0;
        }
        return goTo(self, map.spawnTileX(), map.spawnTileY() + TestMapGenerator.PORTAL_DISTANCE - 1);
    }

    /** Räume der Reihe nach, der Zielraum zuletzt: Rätsel lösen, Truhe öffnen, am Ende durch das Portal. */
    private int explore(PlayerState self, Dungeon dungeon) {
        TileMap map = dungeon.map();
        Tile exit = dungeon.goal().objects().getFirst();
        if (map.get(exit.x(), exit.y()) == TileType.PORTAL) {
            return use(self, exit);
        }
        List<Room> order = dungeon.rooms().stream().sorted(Comparator.comparing(room -> room.type().isGoal())).toList();
        for (Room room : order) {
            if (visited.contains(room) || !canEnter(dungeon, room)) {
                continue;
            }
            Tile open = nextObject(room, map);
            if (open != null) {
                return use(self, open);
            }
            int move = goTo(self, room.centerX(), room.centerY());
            if (tile(self.x()) == room.centerX() && tile(self.y()) == room.centerY()) {
                visited.add(room);
            }
            return move;
        }
        // Alles gesehen, aber noch nicht fertig: Irgendwo steht noch ein Gegner.
        visited.clear();
        return 0;
    }

    /** Ohne geschlossene Tore zwischen dem Start und diesem Raum. */
    private static boolean canEnter(Dungeon dungeon, Room room) {
        for (Room now = room; now.parent() >= 0; now = dungeon.rooms().get(now.parent())) {
            Room before = dungeon.rooms().get(now.parent());
            if (before.gates().stream().anyMatch(gate -> dungeon.map().get(gate.x(), gate.y()) == TileType.GATE)) {
                return false;
            }
        }
        return true;
    }

    /** Nächste Rune der Lösung oder die eigene Truhe, {@code null}, wenn hier nichts mehr zu tun ist. */
    private Tile nextObject(Room room, TileMap map) {
        List<Tile> objects = room.objects();
        if (room.type() == RoomType.TREASURE) {
            return objects.stream().filter(tile -> map.get(tile.x(), tile.y()) == TileType.CHEST).findFirst()
                    .orElse(null);
        }
        if (room.type() != RoomType.PUZZLE || !isLeader()) {
            return null;
        }
        int state = 0;
        for (int i = 0; i < objects.size(); i++) {
            state |= map.get(objects.get(i).x(), objects.get(i).y()) == TileType.RUNE_ON ? 1 << i : 0;
        }
        List<Integer> solution = RunePuzzle.solve(state, objects.size());
        return solution == null || solution.isEmpty() ? null : objects.get(solution.getFirst());
    }

    /** Nur einer berührt die Runen, sonst schalten sich die Spieler gegenseitig um. */
    private boolean isLeader() {
        return client.others(0).stream().noneMatch(other -> !other.state().isOut()
                && other.info().playerId() < client.self().playerId());
    }

    private int use(PlayerState self, Tile object) {
        int move = goTo(self, object.x(), object.y() - 1);
        return move == 0 && ticks % USE_TICKS == 0 ? InputButtons.INTERACT : move;
    }

    private boolean isReachable(PlayerState self, RemoteEnemy enemy) {
        int x = tile(enemy.state().x());
        int y = tile(enemy.state().y());
        return tile(self.x()) == x && tile(self.y()) == y
                || !pathfinder().find(tile(self.x()), tile(self.y()), x, y, MAX_SEARCH_TILES).isEmpty();
    }

    /** 0, sobald die Figur auf diesem Tile steht. */
    private int goTo(PlayerState self, int tileX, int tileY) {
        if (tile(self.x()) == tileX && tile(self.y()) == tileY) {
            path.clear();
            return steer(self, center(tileX), center(tileY));
        }
        return waitForSpikes(self, follow(self, tileX, tileY));
    }

    /** Bleibt vor Stacheln stehen, solange sie nicht sicher eingefahren sind. */
    private int waitForSpikes(PlayerState self, int move) {
        if (path.isEmpty() || client.map().at(self.x(), self.y()).isSpikes()) {
            return move;
        }
        TileType next = client.map().get(path.peek().x(), path.peek().y());
        return next.isSpikes() && TrapCycle.phase(data.dungeon(), next, client.trapTick()) != TrapCycle.Phase.REST
                ? 0 : move;
    }

    private int wander(PlayerState self) {
        if (path.isEmpty()) {
            TileMap map = client.map();
            search(self, random.nextInt(map.width()), random.nextInt(map.height()));
        }
        return followPath(self);
    }

    private int follow(PlayerState self, int tileX, int tileY) {
        if (ticks >= nextPathTick || path.isEmpty()) {
            search(self, tileX, tileY);
        }
        return followPath(self);
    }

    private void search(PlayerState self, int tileX, int tileY) {
        path = pathfinder().find(tile(self.x()), tile(self.y()), tileX, tileY, Integer.MAX_VALUE);
        nextPathTick = ticks + REPATH_TICKS;
    }

    private Pathfinder pathfinder() {
        if (pathfinder == null) {
            pathfinder = new Pathfinder(client.map());
        }
        return pathfinder;
    }

    private int followPath(PlayerState self) {
        while (!path.isEmpty() && steer(self, center(path.peek().x()), center(path.peek().y())) == 0) {
            path.remove();
        }
        return path.isEmpty() ? 0 : steer(self, center(path.peek().x()), center(path.peek().y()));
    }

    private static int steer(PlayerState self, float x, float y) {
        int buttons = 0;
        if (Math.abs(x - self.x()) > STEER_TOLERANCE) {
            buttons |= x > self.x() ? InputButtons.RIGHT : InputButtons.LEFT;
        }
        if (Math.abs(y - self.y()) > STEER_TOLERANCE) {
            buttons |= y > self.y() ? InputButtons.UP : InputButtons.DOWN;
        }
        return buttons;
    }

    private static double distance(PlayerState self, RemoteEnemy enemy) {
        return Math.hypot(enemy.state().x() - self.x(), enemy.state().y() - self.y());
    }

    private static int tile(float position) {
        return (int) Math.floor(position / GameConstants.TILE_SIZE);
    }

    private static float center(int tile) {
        return (tile + 0.5f) * GameConstants.TILE_SIZE;
    }
}
