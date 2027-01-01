package terra.server.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentLinkedQueue;

import terra.server.dungeon.DungeonRun;
import terra.server.entity.ServerPlayer;
import terra.server.net.ClientSession;
import terra.server.net.Interest;
import terra.shared.core.GameConstants;
import terra.shared.data.GameData;
import terra.shared.dungeon.Usable;
import terra.shared.entity.PlayerState;
import terra.shared.entity.Spectating;
import terra.shared.net.Connection;
import terra.shared.net.DisconnectReason;
import terra.shared.net.DungeonResult;
import terra.shared.net.Message;
import terra.shared.net.MessageCodec;
import terra.shared.net.PlayerNames;
import terra.shared.net.ProtocolException;
import terra.shared.net.WorldState;
import terra.shared.world.MapNode;
import terra.shared.world.MapProgress;
import terra.shared.world.Pathfinder.Tile;
import terra.shared.world.WorldMap;

/**
 * Maßgebliche Simulation. Außer {@link #accept} darf nur ein einziger Thread die Methoden aufrufen.
 */
public final class GameServer {
    /** So viele Nachrichten eines Clients werden je Tick höchstens gelesen, der Rest wartet. */
    private static final int MAX_MESSAGES_PER_TICK = 64;
    static final int LOGIN_TIMEOUT_TICKS = 5 * GameConstants.TICKS_PER_SECOND;
    /** Pause nach einer Bereit-Abfrage, damit niemand die anderen damit überhäuft. */
    private static final int VOTE_PAUSE_TICKS = GameConstants.TICKS_PER_SECOND;
    /**
     * So lange gilt der Wunsch nach einem Dungeon. Er kommt über TCP und überholt damit die letzten Schritte zum
     * Portal, die der Server noch nicht verrechnet hat.
     */
    private static final int REQUEST_TICKS = GameConstants.TICKS_PER_SECOND / 2;
    /** Pause zwischen zwei Markierungen eines Spielers auf der Weltkarte. */
    private static final int PING_PAUSE_TICKS = GameConstants.TICKS_PER_SECOND / 2;

    private final long worldSeed;
    private final int dataChecksum;
    private final GameData data;
    private final Area base;
    /** {@code null}, solange niemand unterwegs ist. */
    private Area dungeon;
    /** {@code null}, solange keine Bereit-Abfrage läuft. */
    private ReadyVote vote;
    private Message.ReadyCheck sentVote = Message.ReadyCheck.NONE;
    private int nextVoteTick;
    private final WorldMap worldMap;
    private final int worldMapChecksum;
    /** Gehört der Welt, also allen Spielern gemeinsam. */
    private final MapProgress progress;
    private final Queue<Connection> newConnections = new ConcurrentLinkedQueue<>();
    private final List<ClientSession> sessions = new ArrayList<>();
    /** Wer gerade im Dungeon ist. Alle anderen sind in der Basis. */
    private final Set<ClientSession> travellers = new HashSet<>();
    private int tick;
    private int nextPlayerId = 1;

    public GameServer(long worldSeed, GameData data) {
        this(worldSeed, data, 1);
    }

    /** @param freeLevel bis zu diesem Level sind alle Knoten der Weltkarte von Anfang an offen */
    public GameServer(long worldSeed, GameData data, int freeLevel) {
        this.worldSeed = worldSeed;
        this.dataChecksum = data.checksum();
        this.data = data;
        this.base = Area.base(worldSeed, data);
        this.worldMap = new WorldMap(worldSeed, data.worldMap());
        this.worldMapChecksum = worldMap.checksum();
        this.progress = new MapProgress(freeLevel);
    }

    /** Meldet eine neue Verbindung an. Aus jedem Thread aufrufbar. */
    public void accept(Connection connection) {
        newConnections.add(connection);
    }

    public void tick() {
        tick++;
        acceptWaiting();
        for (ClientSession session : sessions) {
            readMessages(session);
        }
        removeClosed();
        base.tick(tick, playersIn(base));
        checkRequests();
        sendHits(base);
        if (dungeon != null) {
            dungeon.tick(tick, playersIn(dungeon));
            sendHits(dungeon);
            sendTileChanges();
            checkDungeon();
        }
        checkVote();
        if (tick % GameConstants.SNAPSHOT_INTERVAL_TICKS == 0) {
            sendSnapshots();
        }
    }

    public void disconnectAll(DisconnectReason reason) {
        acceptWaiting();
        for (Iterator<ClientSession> iterator = sessions.iterator(); iterator.hasNext(); ) {
            iterator.next().disconnect(reason);
            iterator.remove();
        }
    }

    private void acceptWaiting() {
        Connection connection;
        while ((connection = newConnections.poll()) != null) {
            sessions.add(new ClientSession(connection, tick));
        }
    }

    private void removeClosed() {
        List<Integer> left = new ArrayList<>();
        sessions.removeIf(session -> {
            if (session.connection().isOpen()) {
                return false;
            }
            if (session.player() != null) {
                left.add(session.player().id());
            }
            travellers.remove(session);
            return true;
        });
        left.forEach(id -> broadcast(new Message.PlayerLeft(id)));
    }

    private List<ClientSession> sessionsIn(Area area) {
        return sessions.stream().filter(session -> session.player() != null && areaOf(session) == area).toList();
    }

    private List<ServerPlayer> playersIn(Area area) {
        return sessionsIn(area).stream().map(ClientSession::player).toList();
    }

    private Area areaOf(ClientSession session) {
        return travellers.contains(session) ? dungeon : base;
    }

    /** Beendet den Dungeon bei Niederlage oder wenn alle Spieler getrennt sind. */
    private void checkDungeon() {
        int leaving = dungeon.run().takeLeavingPlayer();
        if (leaving != 0) {
            startVote(0, leaving);
        }
        if (playersIn(dungeon).isEmpty()) {
            closeDungeon();
        } else if (dungeon.battle().isDefeated()) {
            endDungeon(DungeonResult.DEFEATED);
        }
    }

    private void checkRequests() {
        for (ClientSession session : sessionsIn(base)) {
            int node = session.requestedNode(tick);
            if (node != MapNode.BASE) {
                requestDungeon(session, node);
            }
        }
    }

    private void requestDungeon(ClientSession session, int node) {
        PlayerState state = session.player().state();
        Tile portal = Usable.near(base.map(), state.x(), state.y());
        // Ein ehrlicher Client kann hier landen, wenn jemand anders schneller war. Das ist kein Regelverstoß.
        if (dungeon == null && isOpen(node) && !state.isOut() && portal != null) {
            session.forgetRequest();
            startVote(node, session.player().id());
        }
    }

    /** Gibt es den Knoten und ist er freigeschaltet? */
    private boolean isOpen(int id) {
        MapNode node = worldMap.node(id);
        return node != null && progress.status(worldMap, node) != MapProgress.Status.LOCKED;
    }

    private void startVote(int node, int playerId) {
        if (vote == null && tick >= nextVoteTick) {
            vote = new ReadyVote(node, playerId, tick + GameConstants.ticks(data.dungeon().readySeconds()));
        }
    }

    private void answerVote(ClientSession session, boolean ready) {
        if (vote == null || areaOf(session) != voteArea()) {
            return;
        }
        if (ready) {
            vote.accept(session.player().id());
        } else {
            endVote();
        }
    }

    /** Aufgebrochen wird in der Basis, zurückgekehrt aus dem Dungeon. */
    private Area voteArea() {
        return vote.node() == MapNode.BASE ? dungeon : base;
    }

    private void endVote() {
        vote = null;
        nextVoteTick = tick + VOTE_PAUSE_TICKS;
    }

    private void checkVote() {
        if (vote != null) {
            List<ServerPlayer> voters = playersIn(voteArea());
            if (vote.isUnanimous(voters)) {
                int node = vote.node();
                endVote();
                if (node == MapNode.BASE) {
                    endDungeon(dungeon.run().isCompleted() ? DungeonResult.COMPLETED : DungeonResult.ABANDONED);
                } else {
                    startDungeon(worldMap.node(node));
                }
            } else if (voters.isEmpty() || vote.isExpired(tick)) {
                endVote();
            }
        }
        Message.ReadyCheck current = vote == null ? Message.ReadyCheck.NONE : vote.message(playersIn(voteArea()));
        if (!current.equals(sentVote)) {
            sentVote = current;
            broadcast(current);
        }
    }

    private void startDungeon(MapNode node) {
        List<ClientSession> group = sessionsIn(base);
        dungeon = Area.dungeon(worldSeed, node, data, group.size(), tick);
        travellers.addAll(group);
        group.forEach(session -> enter(session, dungeon));
        broadcast(progress());
    }

    private void endDungeon(DungeonResult result) {
        DungeonRun run = dungeon.run();
        if (result == DungeonResult.COMPLETED && progress.complete(dungeon.node())) {
            broadcast(new Message.NodesCompleted(List.of(dungeon.node())));
        }
        for (ClientSession session : sessionsIn(dungeon)) {
            travellers.remove(session);
            enter(session, base);
            session.send(new Message.DungeonEnded(result, dungeon.node(), run.seconds(tick), dungeon.battle().kills(),
                    run.chestsOpenedBy(session.player().id()), run.chestCount()));
        }
        closeDungeon();
    }

    private void closeDungeon() {
        if (vote != null && vote.node() == MapNode.BASE) {
            endVote();
        }
        dungeon = null;
        travellers.clear();
        broadcast(progress());
    }

    private void enter(ClientSession session, Area area) {
        ServerPlayer player = session.player();
        session.enter(area.node(), area.startChecksum(),
                area.spawn(player.slot(), player.state().weapon(), data));
    }

    private Message.Progress progress() {
        return new Message.Progress(progress.freeLevel(), dungeon == null ? MapNode.BASE : dungeon.node());
    }

    private void readMessages(ClientSession session) {
        if (session.player() == null && tick - session.connectedTick() > LOGIN_TIMEOUT_TICKS) {
            session.disconnect(DisconnectReason.LOGIN_TIMEOUT);
            return;
        }
        session.refillMessageBudget();
        try {
            for (int i = 0; i < MAX_MESSAGES_PER_TICK && session.connection().isOpen(); i++) {
                byte[] bytes = session.connection().poll();
                if (bytes == null) {
                    return;
                }
                if (!session.spendMessage()) {
                    session.disconnect(DisconnectReason.TOO_MANY_MESSAGES);
                    return;
                }
                handle(session, MessageCodec.decodeFromClient(bytes));
            }
        } catch (ProtocolException e) {
            session.disconnect(DisconnectReason.INVALID_MESSAGE);
        }
    }

    private void handle(ClientSession session, Message.FromClient message) throws ProtocolException {
        switch (message) {
            case Message.Hello hello -> {
                if (session.player() != null) {
                    throw new ProtocolException("Doppelte Anmeldung");
                }
                join(session, hello);
            }
            case Message.Inputs inputs -> {
                requireJoined(session);
                // Nach einem Ortswechsel treffen noch kurz Eingaben vom alten Ort ein.
                if (inputs.visit() == session.visit()) {
                    session.confirmSnapshot(inputs.snapshotTick());
                    inputs.inputs().forEach(session.player()::receive);
                }
            }
            case Message.StartDungeon start -> {
                requireJoined(session);
                if (areaOf(session) == base) {
                    session.request(start.node(), tick + REQUEST_TICKS);
                }
            }
            case Message.PingNode ping -> {
                requireJoined(session);
                if (areaOf(session) == base && worldMap.node(ping.node()) != null
                        && session.mayPing(tick, PING_PAUSE_TICKS)) {
                    Message.NodePinged pinged = new Message.NodePinged(session.player().id(), ping.node());
                    sessionsIn(base).forEach(present -> present.send(pinged));
                }
            }
            case Message.Answer answer -> {
                requireJoined(session);
                answerVote(session, answer.ready());
            }
        }
    }

    private static void requireJoined(ClientSession session) throws ProtocolException {
        if (session.player() == null) {
            throw new ProtocolException("Nachricht vor der Anmeldung");
        }
    }

    private void join(ClientSession session, Message.Hello hello) {
        if (hello.protocolVersion() != MessageCodec.PROTOCOL_VERSION) {
            session.disconnect(DisconnectReason.WRONG_VERSION);
            return;
        }
        if (hello.dataChecksum() != dataChecksum) {
            session.disconnect(DisconnectReason.WRONG_DATA);
            return;
        }
        Set<Integer> slots = new HashSet<>();
        Set<String> names = new HashSet<>();
        for (ClientSession other : sessions) {
            // Gerade getrennte Spieler geben Platz und Name sofort frei.
            if (other.player() != null && other.connection().isOpen()) {
                slots.add(other.player().slot());
                names.add(other.player().name());
            }
        }
        if (slots.size() >= MessageCodec.MAX_PLAYERS) {
            session.disconnect(DisconnectReason.SERVER_FULL);
            return;
        }
        int slot = 0;
        while (slots.contains(slot)) {
            slot++;
        }
        ServerPlayer player = new ServerPlayer(nextPlayerId++, slot, PlayerNames.unique(hello.name(), names),
                base.spawn(slot, 0, data));
        session.send(new Message.Welcome(player.id(), worldSeed, worldMapChecksum));
        for (ClientSession other : sessions) {
            if (other.player() != null) {
                session.send(joined(other.player()));
            }
        }
        session.join(player);
        broadcast(joined(player));
        session.send(progress());
        sendCompleted(session);
        session.send(sentVote);
        // Läuft gerade ein Dungeon, wartet der Neue hier auf die anderen.
        enter(session, base);
    }

    private void sendCompleted(ClientSession session) {
        List<Integer> nodes = progress.completed();
        for (int from = 0; from < nodes.size(); from += MessageCodec.MAX_COMPLETED_NODES) {
            session.send(new Message.NodesCompleted(
                    nodes.subList(from, Math.min(nodes.size(), from + MessageCodec.MAX_COMPLETED_NODES))));
        }
    }

    private static Message.PlayerJoined joined(ServerPlayer player) {
        return new Message.PlayerJoined(player.id(), player.slot(), player.name());
    }

    private void broadcast(Message.FromServer message) {
        for (ClientSession session : sessions) {
            if (session.player() != null) {
                session.send(message);
            }
        }
    }

    private void sendSnapshots() {
        sendSnapshots(base);
        if (dungeon != null) {
            sendSnapshots(dungeon);
        }
    }

    private void sendSnapshots(Area area) {
        List<ClientSession> present = sessionsIn(area);
        Map<Integer, PlayerState> players = states(present);
        for (ClientSession session : present) {
            PlayerState viewer = viewOf(session, players);
            Interest interest = new Interest(viewer, area.map());
            session.sendSnapshot(tick, new WorldState(players, area.battle().visibleEnemies(viewer, interest),
                    area.battle().visibleProjectiles(viewer, interest)));
        }
    }

    private static Map<Integer, PlayerState> states(List<ClientSession> present) {
        Map<Integer, PlayerState> players = new TreeMap<>();
        present.forEach(session -> players.put(session.player().id(), session.player().state()));
        return players;
    }

    /** Ausgeschiedene sehen, was der beobachtete Mitspieler sieht. */
    private static PlayerState viewOf(ClientSession session, Map<Integer, PlayerState> players) {
        PlayerState own = session.player().state();
        return own.isDead() ? players.getOrDefault(Spectating.target(players), own) : own;
    }

    /** Treffer erfährt nur, wer sie sehen kann. */
    private void sendHits(Area area) {
        List<Message.Hit> hits = area.battle().drainHits();
        if (hits.isEmpty()) {
            return;
        }
        List<ClientSession> present = sessionsIn(area);
        Map<Integer, PlayerState> players = states(present);
        for (ClientSession session : present) {
            Interest interest = new Interest(viewOf(session, players), area.map());
            hits.stream().filter(hit -> interest.contains(hit.x(), hit.y())).forEach(session::send);
        }
    }

    private void sendTileChanges() {
        for (DungeonRun.Change change : dungeon.run().drainChanges()) {
            for (ClientSession session : sessionsIn(dungeon)) {
                if (change.playerId() == 0 || change.playerId() == session.player().id()) {
                    session.send(change.tile());
                }
            }
        }
    }
}
