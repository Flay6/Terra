package terra.server.net;

import java.util.TreeMap;
import java.util.UUID;

import terra.server.entity.ServerPlayer;
import terra.shared.entity.PlayerState;
import terra.shared.net.Connection;
import terra.shared.net.DisconnectReason;
import terra.shared.net.LoginKey;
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
    private Message.Hello hello;
    private String nonce;
    private Message.Purse sentPurse;
    private int requestedNode;
    private int requestEndTick;
    private int nextPingTick;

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

    /** Merkt sich die Anmeldung und fordert den Nachweis an, dass sie vom Besitzer der Kennung kommt. */
    public void challenge(Message.Hello newHello, String newNonce) {
        hello = newHello;
        nonce = newNonce;
        send(new Message.Challenge(newNonce));
    }

    /** Begonnene Anmeldung oder {@code null}. */
    public Message.Hello hello() {
        return hello;
    }

    public boolean isSignedCorrectly(String signature) {
        return LoginKey.verify(hello.publicKey(), hello.playerKey(), nonce, signature);
    }

    public UUID playerKey() {
        return hello.playerKey();
    }

    /** Sendet Gold und Tränke, wenn sie sich geändert haben, und meldet das. */
    public boolean updatePurse() {
        Message.Purse purse = new Message.Purse(player.gold(), player.potions());
        if (purse.equals(sentPurse)) {
            return false;
        }
        sentPurse = purse;
        send(purse);
        return true;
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
    public void enter(int node, int mapChecksum, PlayerState state) {
        visit++;
        forgetRequest();
        confirmedSnapshot = 0;
        sentSnapshots.clear();
        player.enter(state);
        send(new Message.EnterArea(visit, node, mapChecksum, state));
    }

    /** Merkt sich den Wunsch, zu einem Knoten der Weltkarte aufzubrechen. */
    public void request(int node, int endTick) {
        requestedNode = node;
        requestEndTick = endTick;
    }

    /** Gewünschter Knoten oder 0. */
    public int requestedNode(int tick) {
        return tick <= requestEndTick ? requestedNode : 0;
    }

    public void forgetRequest() {
        requestedNode = 0;
    }

    /** Liefert {@code false}, wenn der Spieler zu schnell nacheinander auf die Karte zeigt. */
    public boolean mayPing(int tick, int pauseTicks) {
        if (tick < nextPingTick) {
            return false;
        }
        nextPingTick = tick + pauseTicks;
        return true;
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
