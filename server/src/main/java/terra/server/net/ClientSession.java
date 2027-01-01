package terra.server.net;

import java.util.TreeMap;

import terra.server.entity.ServerPlayer;
import terra.shared.entity.PlayerState;
import terra.shared.net.Connection;
import terra.shared.net.DisconnectReason;
import terra.shared.net.Message;
import terra.shared.net.MessageCodec;
import terra.shared.net.WorldState;

/** Verbindung eines Clients aus Sicht des Servers. Der Spieler fehlt bis zur Anmeldung. */
public final class ClientSession {
    /** Ältere Bestätigungen zählen nicht mehr, dann geht der vollständige Stand hinaus. */
    static final int SNAPSHOT_HISTORY_TICKS = 120;
    /** Ein Client sendet rund 30 Nachrichten/s. Erlaubt sind 120/s, dazu ein Vorrat für Aussetzer. */
    private static final int MESSAGES_PER_TICK = 2;
    private static final int MAX_MESSAGE_BUDGET = 240;

    private final Connection connection;
    private final int connectedTick;
    private final TreeMap<Integer, WorldState> sentSnapshots = new TreeMap<>();
    private int confirmedSnapshot;
    private int visit;
    private int messageBudget = MAX_MESSAGE_BUDGET;
    private ServerPlayer player;
    private int requestedLevel;
    private int requestEndTick;

    public ClientSession(Connection connection, int connectedTick) {
        this.connection = connection;
        this.connectedTick = connectedTick;
    }

    public Connection connection() {
        return connection;
    }

    public int connectedTick() {
        return connectedTick;
    }

    public ServerPlayer player() {
        return player;
    }

    public void join(ServerPlayer newPlayer) {
        player = newPlayer;
    }

    /** Nummer des laufenden Aufenthalts, siehe {@link Message.EnterArea}. */
    public int visit() {
        return visit;
    }

    /** Bringt den Spieler an einen anderen Ort. Alles vom bisherigen Ort ist damit hinfällig. */
    public void enter(int level, int mapChecksum, PlayerState state) {
        visit++;
        forgetRequest();
        confirmedSnapshot = 0;
        sentSnapshots.clear();
        player.enter(state);
        send(new Message.EnterArea(visit, level, mapChecksum, state));
    }

    /** Merkt sich den Wunsch, in einen Dungeon aufzubrechen. */
    public void request(int level, int endTick) {
        requestedLevel = level;
        requestEndTick = endTick;
    }

    /** Gewünschtes Level oder 0. */
    public int requestedLevel(int tick) {
        return tick <= requestEndTick ? requestedLevel : 0;
    }

    public void forgetRequest() {
        requestedLevel = 0;
    }

    public void refillMessageBudget() {
        messageBudget = Math.min(messageBudget + MESSAGES_PER_TICK, MAX_MESSAGE_BUDGET);
    }

    /** Liefert {@code false}, wenn der Client dauerhaft zu viel sendet. */
    public boolean spendMessage() {
        return --messageBudget >= 0;
    }

    /** Werte, die nie gesendet wurden, bleiben ohne Wirkung. */
    public void confirmSnapshot(int tick) {
        if (tick > confirmedSnapshot && sentSnapshots.containsKey(tick)) {
            confirmedSnapshot = tick;
            sentSnapshots.headMap(tick).clear();
        }
    }

    /** Sendet nur die Unterschiede zum letzten bestätigten Stand. */
    public void sendSnapshot(int tick, WorldState world) {
        sentSnapshots.headMap(tick - SNAPSHOT_HISTORY_TICKS).clear();
        WorldState base = sentSnapshots.get(confirmedSnapshot);
        send(Message.Snapshot.between(visit, base == null ? 0 : confirmedSnapshot, base == null ? WorldState.EMPTY : base,
                tick, world, player.lastProcessedSequence()));
        sentSnapshots.put(tick, world);
    }

    public void send(Message.FromServer message) {
        byte[] bytes = MessageCodec.encode(message);
        connection.send(bytes, MessageCodec.deliveryOf(bytes));
    }

    public void disconnect(DisconnectReason reason) {
        send(new Message.Disconnect(reason));
        connection.close();
    }
}
