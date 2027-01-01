package terra.client.core;

import java.io.IOException;
import java.util.List;

import terra.client.net.GameClient;
import terra.client.net.Identity;
import terra.server.core.GameServer;
import terra.server.core.LocalServer;
import terra.shared.data.GameData;
import terra.shared.net.Connection;
import terra.shared.net.LocalAddresses;
import terra.shared.net.NetworkClient;
import terra.shared.net.ServerAddress;
import terra.shared.net.SimulatedConnection;
import terra.shared.net.SimulatedConnection.Conditions;

/** Ein laufendes Spiel: der Client und beim Einzelspieler oder Hosten auch der eigene Server. */
final class GameSession implements AutoCloseable {
    private static final List<Conditions> TEST_CONDITIONS =
            List.of(Conditions.PERFECT, new Conditions(80, 10, 1), new Conditions(150, 20, 2));

    private final LocalServer server;
    private final SimulatedConnection connection;
    private final GameClient client;
    private final ServerAddress inviteAddress;

    private GameSession(LocalServer server, Connection connection, GameData data, String name, Identity identity) {
        this.server = server;
        this.connection = new SimulatedConnection(connection, System::nanoTime, System.nanoTime());
        this.client = new GameClient(this.connection, data, name, identity);
        this.inviteAddress = server == null || server.port() == 0 ? null
                : new ServerAddress(LocalAddresses.find(), server.port());
    }

    static GameSession single(GameData data, String name, Identity identity, GameServer game) {
        LocalServer server = LocalServer.start(game);
        return new GameSession(server, server.connect(), data, name, identity);
    }

    /** Öffnet der Port nicht, ist die Welt danach wieder geschlossen. */
    static GameSession host(GameData data, String name, Identity identity, GameServer game, int port)
            throws IOException {
        LocalServer server = LocalServer.host(game, port);
        return new GameSession(server, server.connect(), data, name, identity);
    }

    static GameSession join(GameData data, String name, Identity identity, ServerAddress address) {
        return new GameSession(null, NetworkClient.connect(address), data, name, identity);
    }

    GameClient client() {
        return client;
    }

    /** Adresse für Mitspieler im selben Netz, nur beim Hosten gesetzt. */
    ServerAddress inviteAddress() {
        return inviteAddress;
    }

    Conditions simulatedConditions() {
        return connection.conditions();
    }

    /** Schaltet durch die Stufen der simulierten Leitung: aus, mittel, schlecht. */
    void nextSimulatedConditions() {
        int next = (TEST_CONDITIONS.indexOf(connection.conditions()) + 1) % TEST_CONDITIONS.size();
        connection.setConditions(TEST_CONDITIONS.get(next));
    }

    @Override
    public void close() {
        client.close();
        if (server != null) {
            server.close();
        }
    }
}
