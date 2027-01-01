package terra.server.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Queue;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentLinkedQueue;

import terra.server.combat.Battle;
import terra.server.entity.ServerPlayer;
import terra.server.net.ClientSession;
import terra.server.net.Interest;
import terra.shared.core.GameConstants;
import terra.shared.data.GameData;
import terra.shared.entity.PlayerMovement;
import terra.shared.entity.PlayerState;
import terra.shared.net.Connection;
import terra.shared.net.DisconnectReason;
import terra.shared.net.Message;
import terra.shared.net.MessageCodec;
import terra.shared.net.PlayerNames;
import terra.shared.net.ProtocolException;
import terra.shared.net.WorldState;
import terra.shared.world.TestMapGenerator;
import terra.shared.world.TileMap;

/**
 * Maßgebliche Simulation. Außer {@link #accept} darf nur ein einziger Thread die Methoden aufrufen.
 */
public final class GameServer {
    /** So viele Nachrichten eines Clients werden je Tick höchstens gelesen, der Rest wartet. */
    private static final int MAX_MESSAGES_PER_TICK = 64;
    static final int LOGIN_TIMEOUT_TICKS = 5 * GameConstants.TICKS_PER_SECOND;
    /** Versatz der Startpunkte je Platz in Pixeln, damit niemand im anderen steht. */
    private static final int[][] SPAWN_OFFSETS = {{0, 0}, {24, 0}, {-24, 0}, {0, -24}};

    private final long worldSeed;
    private final TileMap map;
    private final int mapChecksum;
    private final int dataChecksum;
    private final GameData data;
    private final PlayerMovement movement;
    private final Battle battle;
    private final Queue<Connection> newConnections = new ConcurrentLinkedQueue<>();
    private final List<ClientSession> sessions = new ArrayList<>();
    private int tick;
    private int nextPlayerId = 1;

    public GameServer(long worldSeed, GameData data) {
        this.worldSeed = worldSeed;
        this.map = TestMapGenerator.generate(worldSeed);
        this.mapChecksum = map.checksum();
        this.dataChecksum = data.checksum();
        this.data = data;
        this.movement = new PlayerMovement(map, data);
        this.battle = new Battle(map, data, movement, worldSeed);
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
        List<ServerPlayer> players = sessions.stream().map(ClientSession::player).filter(Objects::nonNull).toList();
        battle.begin(tick, players);
        players.forEach(player -> player.tick(movement, battle::release));
        battle.tick();
        sendHits();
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
            return true;
        });
        left.forEach(id -> broadcast(new Message.PlayerLeft(id)));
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
                if (session.player() == null) {
                    throw new ProtocolException("Eingabe vor der Anmeldung");
                }
                session.confirmSnapshot(inputs.snapshotTick());
                inputs.inputs().forEach(session.player()::receive);
            }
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
                PlayerState.spawn(map.spawnX() + SPAWN_OFFSETS[slot][0], map.spawnY() + SPAWN_OFFSETS[slot][1],
                        data.player()));
        session.send(new Message.Welcome(player.id(), worldSeed, mapChecksum, player.state()));
        for (ClientSession other : sessions) {
            if (other.player() != null) {
                session.send(joined(other.player()));
            }
        }
        session.join(player);
        broadcast(joined(player));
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
        Map<Integer, PlayerState> players = new TreeMap<>();
        for (ClientSession session : sessions) {
            if (session.player() != null) {
                players.put(session.player().id(), session.player().state());
            }
        }
        for (ClientSession session : sessions) {
            if (session.player() != null) {
                PlayerState viewer = session.player().state();
                Interest interest = new Interest(viewer, map);
                session.sendSnapshot(tick, new WorldState(players, battle.visibleEnemies(viewer, interest),
                        battle.visibleProjectiles(viewer, interest)));
            }
        }
    }

    /** Treffer erfährt nur, wer sie sehen kann. */
    private void sendHits() {
        for (Message.Hit hit : battle.drainHits()) {
            for (ClientSession session : sessions) {
                if (session.player() != null
                        && new Interest(session.player().state(), map).contains(hit.x(), hit.y())) {
                    session.send(hit);
                }
            }
        }
    }
}
