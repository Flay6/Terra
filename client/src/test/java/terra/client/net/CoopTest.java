package terra.client.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import terra.client.net.GameClient.Failure;
import terra.client.net.GameClient.RemotePlayer;
import terra.client.net.GameClient.Status;
import terra.server.core.GameServer;
import terra.server.core.LocalServer;
import terra.shared.core.GameConstants;
import terra.shared.core.SplitMix64;
import terra.shared.data.GameData;
import terra.shared.entity.InputButtons;
import terra.shared.entity.PlayerInput;
import terra.shared.entity.PlayerState;
import terra.shared.net.Connection;
import terra.shared.net.MemoryConnection;
import terra.shared.net.NetworkClient;
import terra.shared.net.ServerAddress;
import terra.shared.net.SimulatedConnection;
import terra.shared.net.SimulatedConnection.Conditions;

/** Ein Server mit vier simulierten Clients. */
class CoopTest {
    private static final GameData DATA = TestData.PEACEFUL;
    private static final int CLIENTS = 4;
    private static final float STEP = DATA.player().speed() / GameConstants.TICKS_PER_SECOND;

    private long nanos;

    @Test
    void fourPlayersStayInSyncOnPerfectLine() {
        Result result = simulate(Conditions.PERFECT, 60 * 60);
        assertEquals(0, result.corrections());
        assertEquals(0, result.unevenSteps());
    }

    /** Vorgabe der Projektanweisung: bis 150 ms Ping und 2 % Verlust gut spielbar. */
    @Test
    void fourPlayersMoveSmoothlyOnBadLine() {
        Result result = simulate(new Conditions(150, 20, 2), 60 * 60);
        assertTrue(result.corrections() <= 4, "Korrekturen: " + result.corrections());
        assertTrue(result.unevenSteps() < result.steps() / 100,
                "ungleichmäßig: " + result.unevenSteps() + " von " + result.steps());
    }

    /** Dasselbe über echte TCP- und UDP-Verbindungen auf diesem Rechner. */
    @Test
    void fourPlayersOverRealNetwork() throws IOException, InterruptedException {
        List<GameClient> clients = new ArrayList<>();
        try (LocalServer server = LocalServer.host(7, DATA, 1, 0)) {
            ServerAddress address = new ServerAddress("127.0.0.1", server.port());
            for (int i = 0; i < CLIENTS; i++) {
                clients.add(new GameClient(NetworkClient.connect(address), DATA, "Test", Identity.create()));
            }
            for (int tick = 0; tick < 180; tick++) {
                for (int i = 0; i < CLIENTS; i++) {
                    clients.get(i).tick(PlayerInput.keys(tick < 120 ? 1 << i : 0));
                }
                Thread.sleep(16);
            }
            for (GameClient client : clients) {
                assertEquals(Status.PLAYING, client.status(), () -> "Fehler: " + client.failure());
                assertEquals(CLIENTS, client.playerCount());
                assertEquals(Connection.Path.UDP, client.link().path());
                assertSeesOthersCorrectly(client, clients);
            }
            GameClient fifth = new GameClient(NetworkClient.connect(address), DATA, "Test", Identity.create());
            for (int tick = 0; tick < 300 && fifth.status() == Status.CONNECTING; tick++) {
                fifth.tick(PlayerInput.NONE);
                Thread.sleep(16);
            }
            assertEquals(Failure.SERVER_FULL, fifth.failure());
        }
        for (int tick = 0; tick < 100; tick++) {
            clients.forEach(client -> client.tick(PlayerInput.NONE));
            Thread.sleep(5);
        }
        clients.forEach(client -> assertEquals(Failure.SERVER_CLOSED, client.failure()));
    }

    private record Result(int corrections, int steps, int unevenSteps) {
    }

    /** Läuft mit künstlicher Uhr und ist damit bei jedem Durchlauf gleich. */
    private Result simulate(Conditions conditions, int ticks) {
        GameServer server = new GameServer(7, DATA);
        List<GameClient> clients = new ArrayList<>();
        for (int i = 0; i < CLIENTS; i++) {
            MemoryConnection.Pair pair = MemoryConnection.createPair();
            server.accept(pair.server());
            SimulatedConnection connection = new SimulatedConnection(pair.client(), () -> nanos, i);
            connection.setConditions(conditions);
            clients.add(new GameClient(connection, DATA, "Test", Identity.create()));
        }
        SplitMix64 random = new SplitMix64(5);
        int[] buttons = new int[CLIENTS];
        Map<Integer, PlayerState> seen = new HashMap<>();
        int steps = 0;
        int uneven = 0;
        for (int tick = 0; tick < ticks + 120; tick++) {
            nanos += GameConstants.TICK_NANOS;
            for (int i = 0; i < CLIENTS; i++) {
                if (tick % 40 == i * 10) {
                    buttons[i] = tick < ticks ? random.nextInt(InputButtons.MOVEMENT + 1) : 0;
                }
                clients.get(i).tick(PlayerInput.keys(buttons[i]));
            }
            server.tick();
            for (RemotePlayer other : clients.getFirst().others(0)) {
                PlayerState previous = seen.put(other.info().playerId(), other.state());
                if (tick > 120 && previous != null) {
                    double distance = Math.hypot(other.state().x() - previous.x(), other.state().y() - previous.y());
                    steps++;
                    // Schneller als erlaubt heißt sichtbar ruckeln. 30 % Spielraum für die Uhrenanpassung.
                    uneven += distance > STEP * 1.3 ? 1 : 0;
                }
            }
        }
        int corrections = 0;
        for (GameClient client : clients) {
            assertEquals(Status.PLAYING, client.status());
            assertSeesOthersCorrectly(client, clients);
            corrections += client.prediction().corrections();
        }
        return new Result(corrections, steps, uneven);
    }

    /** Alle stehen inzwischen, also muss jeder jeden genau dort sehen, wo er sich selbst sieht. */
    private static void assertSeesOthersCorrectly(GameClient client, List<GameClient> all) {
        Map<Integer, PlayerState> own = new HashMap<>();
        all.forEach(other -> own.put(other.self().playerId(), other.prediction().state()));
        List<RemotePlayer> others = client.others(0);
        assertEquals(CLIENTS - 1, others.size());
        others.forEach(other -> assertEquals(own.get(other.info().playerId()), other.state()));
    }
}
