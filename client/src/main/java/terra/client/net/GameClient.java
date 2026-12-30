package terra.client.net;

import terra.shared.data.GameData;
import terra.shared.entity.PlayerMovement;
import terra.shared.net.Connection;
import terra.shared.net.DisconnectReason;
import terra.shared.net.Message;
import terra.shared.net.MessageCodec;
import terra.shared.net.ProtocolException;
import terra.shared.world.TestMapGenerator;
import terra.shared.world.TileMap;

/** Spielsitzung aus Sicht des Clients, ohne Grafik und damit testbar. */
public final class GameClient {
    public enum Status {
        CONNECTING,
        PLAYING,
        FAILED
    }

    public enum Failure {
        WRONG_VERSION,
        MAP_MISMATCH,
        INVALID_MESSAGE,
        SERVER_CLOSED,
        SERVER_ERROR,
        SERVER_FULL,
        CONNECTION_LOST
    }

    private final Connection connection;
    private final GameData data;
    private Status status = Status.CONNECTING;
    private Failure failure;
    private int playerId;
    private long worldSeed;
    private TileMap map;
    private Prediction prediction;
    private int lastServerTick;

    public GameClient(Connection connection, GameData data) {
        this.connection = connection;
        this.data = data;
        send(new Message.Hello(MessageCodec.PROTOCOL_VERSION), Connection.Delivery.RELIABLE);
    }

    /** Verarbeitet empfangene Nachrichten und danach die Eingabe eines Ticks. */
    public void tick(int buttons) {
        readMessages();
        if (status == Status.PLAYING) {
            send(prediction.tick(buttons), Connection.Delivery.UNRELIABLE);
        }
    }

    public void close() {
        connection.close();
    }

    public Status status() {
        return status;
    }

    /** Grund des Abbruchs, nur im Status {@link Status#FAILED} gesetzt. */
    public Failure failure() {
        return failure;
    }

    public long worldSeed() {
        return worldSeed;
    }

    /** Karte, ab Status {@link Status#PLAYING} gesetzt. */
    public TileMap map() {
        return map;
    }

    /** Eigene Figur, ab Status {@link Status#PLAYING} gesetzt. */
    public Prediction prediction() {
        return prediction;
    }

    public int lastServerTick() {
        return lastServerTick;
    }

    private void send(Message.FromClient message, Connection.Delivery delivery) {
        connection.send(MessageCodec.encode(message), delivery);
    }

    private void readMessages() {
        while (status != Status.FAILED) {
            // Vor dem Lesen prüfen: Eine Abschiedsnachricht liegt beim Schließen schon in der Warteschlange.
            boolean open = connection.isOpen();
            byte[] bytes = connection.poll();
            if (bytes == null) {
                if (!open) {
                    fail(Failure.CONNECTION_LOST);
                }
                return;
            }
            try {
                handle(MessageCodec.decodeFromServer(bytes));
            } catch (ProtocolException e) {
                fail(Failure.INVALID_MESSAGE);
            }
        }
    }

    private void handle(Message.FromServer message) throws ProtocolException {
        switch (message) {
            case Message.Welcome welcome -> start(welcome);
            case Message.Snapshot snapshot -> apply(snapshot);
            case Message.Disconnect disconnect -> fail(toFailure(disconnect.reason()));
        }
    }

    private void start(Message.Welcome welcome) throws ProtocolException {
        if (status != Status.CONNECTING) {
            throw new ProtocolException("Doppelte Begrüßung");
        }
        TileMap generated = TestMapGenerator.generate(welcome.worldSeed());
        if (generated.checksum() != welcome.mapChecksum()) {
            fail(Failure.MAP_MISMATCH);
            return;
        }
        playerId = welcome.playerId();
        worldSeed = welcome.worldSeed();
        map = generated;
        prediction = new Prediction(new PlayerMovement(map, data.player()), welcome.state());
        status = Status.PLAYING;
    }

    private void apply(Message.Snapshot snapshot) throws ProtocolException {
        if (status != Status.PLAYING) {
            throw new ProtocolException("Zustand vor der Begrüßung");
        }
        if (snapshot.tick() <= lastServerTick) {
            return;
        }
        lastServerTick = snapshot.tick();
        for (Message.PlayerEntry entry : snapshot.players()) {
            if (entry.playerId() == playerId) {
                prediction.reconcile(entry.state(), snapshot.lastInputSequence());
            }
        }
    }

    private void fail(Failure reason) {
        status = Status.FAILED;
        failure = reason;
        connection.close();
    }

    private static Failure toFailure(DisconnectReason reason) {
        return switch (reason) {
            case WRONG_VERSION -> Failure.WRONG_VERSION;
            case INVALID_MESSAGE -> Failure.INVALID_MESSAGE;
            case SERVER_CLOSED -> Failure.SERVER_CLOSED;
            case SERVER_ERROR -> Failure.SERVER_ERROR;
            case SERVER_FULL -> Failure.SERVER_FULL;
        };
    }
}
