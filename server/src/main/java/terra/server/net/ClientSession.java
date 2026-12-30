package terra.server.net;

import terra.server.entity.ServerPlayer;
import terra.shared.net.Connection;
import terra.shared.net.DisconnectReason;
import terra.shared.net.Message;
import terra.shared.net.MessageCodec;

/** Verbindung eines Clients aus Sicht des Servers. Der Spieler fehlt bis zur Anmeldung. */
public final class ClientSession {
    private final Connection connection;
    private ServerPlayer player;

    public ClientSession(Connection connection) {
        this.connection = connection;
    }

    public Connection connection() {
        return connection;
    }

    public ServerPlayer player() {
        return player;
    }

    public void join(ServerPlayer newPlayer) {
        player = newPlayer;
    }

    public void send(Message.FromServer message, Connection.Delivery delivery) {
        connection.send(MessageCodec.encode(message), delivery);
    }

    public void disconnect(DisconnectReason reason) {
        send(new Message.Disconnect(reason), Connection.Delivery.RELIABLE);
        connection.close();
    }
}
