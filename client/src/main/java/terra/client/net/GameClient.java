package terra.client.net;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import terra.shared.data.GameData;
import terra.shared.entity.PlayerMovement;
import terra.shared.entity.PlayerState;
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
        WRONG_DATA,
        TOO_MANY_MESSAGES,
        LOGIN_TIMEOUT,
        UNREACHABLE,
        CONNECTION_LOST
    }

    /** Figur eines Mitspielers, so wie sie jetzt zu zeichnen ist. */
    public record RemotePlayer(Message.PlayerJoined info, PlayerState state) {
    }

    /** Jedes Paket enthält die Eingaben von zwei Ticks neu, dazu alle noch unbestätigten. */
    private static final int INPUT_INTERVAL_TICKS = 2;
    /** So alt darf der Stand höchstens sein, auf den sich ein Zustandsupdate bezieht. */
    private static final int SNAPSHOT_HISTORY_TICKS = 120;

    private final Connection connection;
    private final GameData data;
    private Status status = Status.CONNECTING;
    private Failure failure;
    private int playerId;
    private long worldSeed;
    private TileMap map;
    private Prediction prediction;
    private final Map<Integer, Message.PlayerJoined> players = new TreeMap<>();
    private final Map<Integer, Interpolation> others = new TreeMap<>();
    private final TreeMap<Integer, Map<Integer, PlayerState>> snapshots = new TreeMap<>();
    private final SnapshotClock clock = new SnapshotClock();
    private long ticks;
    private int lastServerTick;

    public GameClient(Connection connection, GameData data, String name) {
        this.connection = connection;
        this.data = data;
        send(new Message.Hello(MessageCodec.PROTOCOL_VERSION, data.checksum(), name));
    }

    /** Verarbeitet empfangene Nachrichten und danach die Eingabe eines Ticks. */
    public void tick(int buttons) {
        ticks++;
        readMessages();
        if (status == Status.PLAYING) {
            prediction.tick(buttons);
            if (ticks % INPUT_INTERVAL_TICKS == 0) {
                send(new Message.Inputs(lastServerTick, prediction.unconfirmed()));
            }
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

    /** Eigener Eintrag in der Spielerliste, {@code null} kurz nach dem Beitritt. */
    public Message.PlayerJoined self() {
        return players.get(playerId);
    }

    public int playerCount() {
        return players.size();
    }

    /** Alle Mitspieler zum aktuellen Zeitpunkt, {@code alpha} ist der Anteil des angefangenen Ticks. */
    public List<RemotePlayer> others(float alpha) {
        double tick = clock.playbackTick(ticks, alpha);
        List<RemotePlayer> result = new ArrayList<>();
        others.forEach((id, interpolation) -> {
            Message.PlayerJoined info = players.get(id);
            // Zustände kommen über UDP und können die Vorstellung des Spielers überholen.
            if (info != null) {
                result.add(new RemotePlayer(info, interpolation.at(tick)));
            }
        });
        return result;
    }

    public Connection.Link link() {
        return connection.link();
    }

    private void send(Message.FromClient message) {
        byte[] bytes = MessageCodec.encode(message);
        connection.send(bytes, MessageCodec.deliveryOf(bytes));
    }

    private void readMessages() {
        while (status != Status.FAILED) {
            // Vor dem Lesen prüfen: Eine Abschiedsnachricht liegt beim Schließen schon in der Warteschlange.
            boolean open = connection.isOpen();
            byte[] bytes = connection.poll();
            if (bytes == null) {
                if (!open) {
                    fail(status == Status.CONNECTING ? Failure.UNREACHABLE : Failure.CONNECTION_LOST);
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
            case Message.PlayerJoined joined -> players.put(joined.playerId(), joined);
            case Message.PlayerLeft left -> players.remove(left.playerId());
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

    private void apply(Message.Snapshot snapshot) {
        // UDP kann die Begrüßung überholen und Updates vertauschen.
        if (status != Status.PLAYING || snapshot.tick() <= lastServerTick) {
            return;
        }
        Map<Integer, PlayerState> base = snapshot.baseTick() == 0 ? Map.of() : snapshots.get(snapshot.baseTick());
        if (base == null) {
            return;
        }
        Map<Integer, PlayerState> states = snapshot.applyTo(base);
        lastServerTick = snapshot.tick();
        snapshots.put(snapshot.tick(), states);
        snapshots.headMap(snapshot.tick() - SNAPSHOT_HISTORY_TICKS).clear();
        clock.received(snapshot.tick(), ticks);
        others.keySet().retainAll(states.keySet());
        states.forEach((id, state) -> {
            if (id == playerId) {
                prediction.reconcile(state, snapshot.lastInputSequence());
            } else {
                others.computeIfAbsent(id, key -> new Interpolation()).add(snapshot.tick(), state);
            }
        });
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
            case WRONG_DATA -> Failure.WRONG_DATA;
            case TOO_MANY_MESSAGES -> Failure.TOO_MANY_MESSAGES;
            case LOGIN_TIMEOUT -> Failure.LOGIN_TIMEOUT;
        };
    }
}
