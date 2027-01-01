package terra.client.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.fail;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import terra.client.net.GameClient;
import terra.client.net.Identity;
import terra.server.core.GameServer;
import terra.server.save.CharacterSave;
import terra.server.save.SaveException;
import terra.server.save.WorldFolder;
import terra.server.save.WorldSave;
import terra.server.save.Worlds;
import terra.shared.base.BuildingType;
import terra.shared.base.Resources;
import terra.shared.core.GameConstants;
import terra.shared.data.GameData;
import terra.shared.entity.InputButtons;
import terra.shared.entity.PlayerInput;
import terra.shared.entity.PlayerState;
import terra.shared.net.DisconnectReason;
import terra.shared.net.MemoryConnection;
import terra.shared.net.SimulatedConnection;
import terra.shared.net.SimulatedConnection.Conditions;
import terra.shared.world.Pathfinder;
import terra.shared.world.Pathfinder.Tile;
import terra.shared.world.TileMap;

/** Vier Clients bauen an schlechter Leitung gemeinsam aus, danach geht es nach einem Neustart genau so weiter. */
class CoopBaseTest {
    private static final GameData DATA = GameData.load();
    private static final Conditions BAD_LINE = new Conditions(150, 20, 2);
    private static final int PLAYERS = 4;

    @TempDir
    private Path home;
    private long nanos;
    private GameServer server;
    private final List<GameClient> clients = new ArrayList<>();
    private final List<Deque<Tile>> paths = new ArrayList<>();

    @Test
    void fourPlayersShareTheBaseAndFindItAgain() throws SaveException {
        List<Identity> players = new ArrayList<>();
        List<CharacterSave> characters = new ArrayList<>();
        for (int i = 0; i < PLAYERS; i++) {
            Identity identity = Identity.create();
            players.add(identity);
            characters.add(new CharacterSave(identity.id(), identity.publicKey(), "Spieler" + i, "bow", 100, 0));
        }
        WorldSave world = GameServer.newWorld(7, DATA, 1);
        Worlds worlds = new Worlds(home);
        try (WorldFolder folder = worlds.open("test", world)) {
            folder.save(new WorldSave(7, 1, List.of(), world.base().withStock(new Resources(100, 100, 100, 0)), 0),
                    characters);
        }

        start(worlds, players);
        for (GameClient client : clients) {
            assertEquals(100, client.purse().gold());
            assertEquals("bow", DATA.weapons().get(client.prediction().state().weapon()).id());
        }
        walk(List.of(BuildingType.FORGE, BuildingType.FORGE, BuildingType.ALCHEMIST, BuildingType.TRAINING));
        // Zwei Spieler bestätigen denselben Ausbau im selben Moment: Nur einer zahlt, und nur eine Stufe entsteht.
        clients.get(0).upgrade(BuildingType.FORGE);
        clients.get(1).upgrade(BuildingType.FORGE);
        clients.get(2).upgrade(BuildingType.ALCHEMIST);
        clients.get(3).upgrade(BuildingType.TRAINING);
        run(() -> clients.stream().allMatch(client -> client.base().levels().equals(List.of(1, 1, 1, 1, 1, 0))));
        clients.get(2).buyPotion();
        run(() -> clients.get(2).purse().potions() == 1);
        assertEquals(160, clients.get(0).purse().gold() + clients.get(1).purse().gold());
        assertEquals(58, clients.get(2).purse().gold());
        assertEquals(65, clients.get(3).purse().gold());
        Resources left = new Resources(40, 67, 80, 0);
        for (GameClient client : clients) {
            assertEquals(left, client.base().stock());
            assertEquals(105, client.stats().health(), 0.01);
        }
        server.stop(DisconnectReason.SERVER_CLOSED);

        start(worlds, players);
        for (GameClient client : clients) {
            assertEquals(List.of(1, 1, 1, 1, 1, 0), client.base().levels());
            assertEquals(left, client.base().stock());
        }
        assertEquals(58, clients.get(2).purse().gold());
        assertEquals(1, clients.get(2).purse().potions());
        server.stop(DisconnectReason.SERVER_CLOSED);
    }

    private void start(Worlds worlds, List<Identity> players) throws SaveException {
        WorldFolder folder = worlds.open("test", GameServer.newWorld(99, DATA, 1));
        server = new GameServer(DATA, folder.world(), folder);
        clients.clear();
        paths.clear();
        for (int i = 0; i < PLAYERS; i++) {
            MemoryConnection.Pair pair = MemoryConnection.createPair();
            server.accept(pair.server());
            SimulatedConnection connection = new SimulatedConnection(pair.client(), () -> nanos, i);
            connection.setConditions(BAD_LINE);
            clients.add(new GameClient(connection, DATA, "Spieler" + i, players.get(i)));
            paths.add(new ArrayDeque<>());
        }
        run(() -> clients.stream().allMatch(client -> client.status() == GameClient.Status.PLAYING
                && client.playerCount() == PLAYERS));
    }

    /** Jeder Client läuft vor sein Gebäude. */
    private void walk(List<BuildingType> goals) {
        for (int i = 0; i < PLAYERS; i++) {
            TileMap map = clients.get(i).map();
            PlayerState state = clients.get(i).prediction().state();
            BuildingType goal = goals.get(i);
            paths.set(i, new Pathfinder(map).find(tile(state.x()), tile(state.y()),
                    map.spawnTileX() + goal.left() + goal.width() / 2, map.spawnTileY() + goal.bottom() - 1,
                    Integer.MAX_VALUE));
        }
        run(() -> paths.stream().allMatch(Deque::isEmpty));
        for (int i = 0; i < PLAYERS; i++) {
            assertEquals(goals.get(i), clients.get(i).building());
            assertNull(clients.get(i).rules().upgrade(clients.get(i).base(), clients.get(i).purse().gold(),
                    goals.get(i)));
        }
        // Erst wenn der Server die letzten Schritte kennt, gilt die Figur auch dort als angekommen.
        long end = nanos + 1_000_000_000L;
        run(() -> nanos > end);
    }

    private void run(BooleanSupplier done) {
        for (int tick = 0; tick < 60 * GameConstants.TICKS_PER_SECOND; tick++) {
            nanos += GameConstants.TICK_NANOS;
            for (int i = 0; i < PLAYERS; i++) {
                clients.get(i).tick(step(clients.get(i), paths.get(i)));
            }
            server.tick();
            if (done.getAsBoolean()) {
                return;
            }
        }
        clients.forEach(client -> assertEquals(GameClient.Status.PLAYING, client.status(), () -> "" + client.failure()));
        fail("Nicht rechtzeitig fertig");
    }

    private static PlayerInput step(GameClient client, Deque<Tile> path) {
        if (client.status() != GameClient.Status.PLAYING) {
            return PlayerInput.NONE;
        }
        PlayerState state = client.prediction().state();
        if (path.isEmpty()) {
            return new PlayerInput(0, 0, state.weapon(), 0);
        }
        float dx = (path.peek().x() + 0.5f) * GameConstants.TILE_SIZE - state.x();
        float dy = (path.peek().y() + 0.5f) * GameConstants.TILE_SIZE - state.y();
        int buttons = (Math.abs(dx) <= 2 ? 0 : dx > 0 ? InputButtons.RIGHT : InputButtons.LEFT)
                | (Math.abs(dy) <= 2 ? 0 : dy > 0 ? InputButtons.UP : InputButtons.DOWN);
        if (buttons == 0) {
            path.remove();
        }
        return new PlayerInput(buttons, 0, state.weapon(), 0);
    }

    private static int tile(float position) {
        return (int) Math.floor(position / GameConstants.TILE_SIZE);
    }
}
