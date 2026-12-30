package terra.server.core;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

import terra.server.entity.ServerPlayer;
import terra.server.net.ClientSession;
import terra.shared.core.GameConstants;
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

/**
 * Maßgebliche Simulation. Außer {@link #accept} darf nur ein einziger Thread die Methoden aufrufen.
 */
public final class GameServer {
    /** So viele Nachrichten eines Clients werden je Tick höchstens gelesen, der Rest wartet. */
    private static final int MAX_MESSAGES_PER_TICK = 64;

    private final long worldSeed;
    private final TileMap map;
    private final int mapChecksum;
    private final PlayerMovement movement;
    private final Queue<Connection> newConnections = new ConcurrentLinkedQueue<>();
    private final List<ClientSession> sessions = new ArrayList<>();
    private int tick;
    private int nextPlayerId = 1;

    public GameServer(long worldSeed, GameData data) {
        this.worldSeed = worldSeed;
        this.map = TestMapGenerator.generate(worldSeed);
        this.mapChecksum = map.checksum();
        this.movement = new PlayerMovement(map, data.player());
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
        sessions.removeIf(session -> !session.connection().isOpen());
        for (ClientSession session : sessions) {
            if (session.player() != null) {
                session.player().tick(movement);
            }
        }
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
            sessions.add(new ClientSession(connection));
        }
    }

    private void readMessages(ClientSession session) {
        try {
            for (int i = 0; i < MAX_MESSAGES_PER_TICK && session.connection().isOpen(); i++) {
                byte[] bytes = session.connection().poll();
                if (bytes == null) {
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
            case Message.Input input -> {
                if (session.player() == null) {
                    throw new ProtocolException("Eingabe vor der Anmeldung");
                }
                session.player().receive(input);
            }
        }
    }

    private void join(ClientSession session, Message.Hello hello) {
        if (hello.protocolVersion() != MessageCodec.PROTOCOL_VERSION) {
            session.disconnect(DisconnectReason.WRONG_VERSION);
            return;
        }
        if (sessions.stream().filter(other -> other.player() != null).count() >= MessageCodec.MAX_PLAYERS) {
            session.disconnect(DisconnectReason.SERVER_FULL);
            return;
        }
        ServerPlayer player = new ServerPlayer(nextPlayerId++, PlayerState.standingAt(map.spawnX(), map.spawnY()));
        session.join(player);
        session.send(new Message.Welcome(player.id(), worldSeed, mapChecksum, player.state()),
                Connection.Delivery.RELIABLE);
    }

    private void sendSnapshots() {
        List<Message.PlayerEntry> players = new ArrayList<>();
        for (ClientSession session : sessions) {
            if (session.player() != null) {
                players.add(new Message.PlayerEntry(session.player().id(), session.player().state()));
            }
        }
        for (ClientSession session : sessions) {
            if (session.player() != null) {
                session.send(new Message.Snapshot(tick, session.player().lastProcessedSequence(), players),
                        Connection.Delivery.UNRELIABLE);
            }
        }
    }
}
