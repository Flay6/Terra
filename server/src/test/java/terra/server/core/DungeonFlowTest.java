package terra.server.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import terra.shared.data.GameData;
import terra.shared.dungeon.DungeonGenerator;
import terra.shared.entity.InputButtons;
import terra.shared.entity.PlayerInput;
import terra.shared.entity.PlayerState;
import terra.shared.net.Connection;
import terra.shared.net.Connection.Delivery;
import terra.shared.net.DisconnectReason;
import terra.shared.net.DungeonResult;
import terra.shared.net.MemoryConnection;
import terra.shared.net.Message;
import terra.shared.net.MessageCodec;
import terra.shared.net.ProtocolException;
import terra.shared.world.MapNode;
import terra.shared.world.WorldMap;

/** Aufbruch, Bereit-Abfrage und Rückweg, gesteuert wie von echten Clients. */
class DungeonFlowTest {
    private static final GameData DATA = GameData.load();
    private static final int SEED = 42;

    private final WorldMap worldMap = new WorldMap(SEED, DATA.worldMap());
    private final GameServer server = new GameServer(SEED, DATA, 3);
    private final List<Player> players = new ArrayList<>();

    /** Ein Client, der nur das Nötigste versteht. */
    private final class Player {
        final Connection connection;
        final List<Message.FromServer> received = new ArrayList<>();
        int visit;
        /** Knoten der Weltkarte oder 0 in der Basis. */
        int node;
        int sequence;
        int buttons;
        PlayerState state;

        Player() {
            MemoryConnection.Pair pair = MemoryConnection.createPair();
            server.accept(pair.server());
            connection = pair.client();
            send(new Message.Hello(MessageCodec.PROTOCOL_VERSION, DATA.checksum(), "Anna"));
            players.add(this);
        }

        void send(Message.FromClient message) {
            connection.send(MessageCodec.encode(message), Delivery.RELIABLE);
        }

        void read() {
            try {
                byte[] bytes;
                while ((bytes = connection.poll()) != null) {
                    Message.FromServer message = MessageCodec.decodeFromServer(bytes);
                    received.add(message);
                    if (message instanceof Message.EnterArea area) {
                        visit = area.visit();
                        node = area.node();
                        state = area.state();
                        sequence = 0;
                    }
                }
            } catch (ProtocolException e) {
                throw new AssertionError(e);
            }
        }

        <T> T last(Class<T> type) {
            List<T> all = all(type);
            return all.isEmpty() ? null : all.getLast();
        }

        <T> List<T> all(Class<T> type) {
            return received.stream().filter(type::isInstance).map(type::cast).toList();
        }
    }

    @Test
    void singlePlayerStartsAtOnceAndCanReturn() {
        Player player = joinAtPortal();
        player.send(new Message.StartDungeon(node(2).id()));
        run(3);
        assertEquals(node(2).id(), player.node);
        assertEquals(2, player.visit);
        Message.EnterArea area = player.last(Message.EnterArea.class);
        assertEquals(DungeonGenerator.generate(SEED, node(2), DATA.dungeon()).map().checksum(), area.mapChecksum());
        assertEquals(new Message.Progress(3, node(2).id()), player.last(Message.Progress.class));

        leaveThroughStartPortal(player);
        assertEquals(0, player.node);
        assertEquals(DungeonResult.ABANDONED, player.last(Message.DungeonEnded.class).result());
        assertEquals(new Message.Progress(3, 0), player.last(Message.Progress.class));
    }

    @Test
    void groupStartsOnlyWhenEveryoneIsReady() {
        Player first = joinAtPortal();
        Player second = join();
        first.send(new Message.StartDungeon(node(1).id()));
        run(5);
        assertEquals(0, first.node);
        Message.ReadyCheck check = second.last(Message.ReadyCheck.class);
        assertTrue(check.isRunning() && check.isReady(0) && !check.isReady(1));
        second.send(new Message.Answer(true));
        run(3);
        assertEquals(node(1).id(), first.node);
        assertEquals(node(1).id(), second.node);
        assertFalse(second.last(Message.ReadyCheck.class).isRunning());

        // Auch zurück geht es nur gemeinsam.
        leaveThroughStartPortal(first);
        assertEquals(node(1).id(), first.node);
        second.send(new Message.Answer(true));
        run(3);
        assertEquals(0, first.node);
        assertEquals(0, second.node);
    }

    @Test
    void refusalAndTimeoutCancelTheStart() {
        Player first = joinAtPortal();
        Player second = join();
        first.send(new Message.StartDungeon(node(1).id()));
        run(2);
        second.send(new Message.Answer(false));
        run(2);
        assertFalse(first.last(Message.ReadyCheck.class).isRunning());
        // Sofort noch einmal fragen geht nicht.
        first.send(new Message.StartDungeon(node(1).id()));
        run(2);
        assertFalse(first.last(Message.ReadyCheck.class).isRunning());
        run(60);
        first.send(new Message.StartDungeon(node(1).id()));
        run(2);
        assertTrue(first.last(Message.ReadyCheck.class).isRunning());
        run((int) (DATA.dungeon().readySeconds() * 60) + 2);
        assertFalse(first.last(Message.ReadyCheck.class).isRunning());
        assertEquals(0, first.node);
    }

    /** Der Client ist dem Server ein paar Ticks voraus: Der Wunsch kommt an, bevor die Figur dort am Portal steht. */
    @Test
    void requestJustBeforeReachingThePortalCounts() {
        Player player = join();
        player.buttons = InputButtons.UP;
        run(10);
        player.send(new Message.StartDungeon(node(1).id()));
        run(2);
        assertEquals(0, player.node);
        run(25);
        assertEquals(node(1).id(), player.node);
    }

    @Test
    void oldRequestIsForgotten() {
        Player player = join();
        player.send(new Message.StartDungeon(node(1).id()));
        run(40);
        player.buttons = InputButtons.UP;
        run(60);
        assertEquals(0, player.node);
    }

    @Test
    void invalidRequestsAreIgnored() {
        Player far = join();
        far.send(new Message.StartDungeon(node(1).id()));
        run(3);
        assertEquals(0, far.node);

        Player near = joinAtPortal();
        near.send(new Message.StartDungeon(node(4).id()));
        near.send(new Message.Answer(true));
        run(3);
        near.send(new Message.StartDungeon(MapNode.idOf(1, freeLane())));
        run(3);
        assertEquals(0, near.node);
        assertFalse(near.last(Message.ReadyCheck.class).isRunning());
        assertTrue(near.connection.isOpen());
    }

    @Test
    void requestBeforeHelloDisconnects() throws ProtocolException {
        MemoryConnection.Pair pair = MemoryConnection.createPair();
        server.accept(pair.server());
        pair.client().send(MessageCodec.encode(new Message.StartDungeon(node(1).id())), Delivery.RELIABLE);
        server.tick();
        assertFalse(pair.client().isOpen());
        assertEquals(new Message.Disconnect(DisconnectReason.INVALID_MESSAGE),
                MessageCodec.decodeFromServer(pair.client().poll()));
    }

    /** Wer dazukommt, wartet in der Basis und sieht die Gruppe im Dungeon nicht. */
    @Test
    void latePlayerWaitsInBase() {
        Player first = joinAtPortal();
        first.send(new Message.StartDungeon(node(1).id()));
        run(3);
        assertEquals(node(1).id(), first.node);
        Player late = joinAtPortal();
        run(4);
        assertEquals(0, late.node);
        assertEquals(new Message.Progress(3, node(1).id()), late.last(Message.Progress.class));
        late.send(new Message.StartDungeon(node(1).id()));
        run(4);
        assertEquals(0, late.node);
        assertFalse(late.last(Message.ReadyCheck.class).isRunning());
        for (Player player : players) {
            assertEquals(1, player.last(Message.Snapshot.class).players().changed().size());
        }
        leaveThroughStartPortal(first);
        run(4);
        assertEquals(2, late.last(Message.Snapshot.class).players().changed().size());
    }

    @Test
    void dungeonClosesWhenEveryoneLeaves() {
        Player first = joinAtPortal();
        first.send(new Message.StartDungeon(node(1).id()));
        run(3);
        Player late = join();
        first.connection.close();
        players.remove(first);
        run(3);
        assertEquals(new Message.Progress(3, 0), late.last(Message.Progress.class));
        assertNull(late.last(Message.DungeonEnded.class));
    }

    /** Verspätete Eingaben vom alten Ort dürfen die Figur am neuen nicht bewegen. */
    @Test
    void inputsOfOldAreaAreIgnored() {
        Player player = joinAtPortal();
        player.send(new Message.StartDungeon(node(1).id()));
        run(3);
        PlayerState before = player.state;
        for (int i = 0; i < 20; i++) {
            player.send(new Message.Inputs(1, 0, List.of(new Message.Input(1000 + i,
                    PlayerInput.keys(InputButtons.RIGHT)))));
        }
        run(20);
        assertEquals(before.x(), player.last(Message.Snapshot.class).players().changed().get(1).x());
    }

    /** Die Gruppe zeigt sich in der Basis gegenseitig Ziele, aber nicht beliebig oft und nur echte Knoten. */
    @Test
    void pingsReachEveryoneInTheBase() {
        Player first = join();
        Player second = join();
        first.send(new Message.PingNode(node(7).id()));
        first.send(new Message.PingNode(node(8).id()));
        run(2);
        for (Player player : players) {
            assertEquals(List.of(new Message.NodePinged(1, node(7).id())), player.all(Message.NodePinged.class));
        }
        run(40);
        first.send(new Message.PingNode(MapNode.idOf(1, freeLane())));
        second.send(new Message.PingNode(node(8).id()));
        run(2);
        assertEquals(new Message.NodePinged(2, node(8).id()), first.last(Message.NodePinged.class));
        assertEquals(2, first.all(Message.NodePinged.class).size());
        assertTrue(first.connection.isOpen());
    }

    @Test
    void travellersNeitherSendNorReceivePings() {
        Player first = joinAtPortal();
        first.send(new Message.StartDungeon(node(1).id()));
        run(3);
        Player late = join();
        first.send(new Message.PingNode(node(1).id()));
        run(2);
        late.send(new Message.PingNode(node(2).id()));
        run(2);
        assertTrue(first.all(Message.NodePinged.class).isEmpty());
        assertEquals(1, late.all(Message.NodePinged.class).size());
    }

    private void leaveThroughStartPortal(Player player) {
        player.buttons = InputButtons.UP;
        run(60);
        player.buttons = InputButtons.INTERACT;
        run(5);
        player.buttons = 0;
        run(3);
    }

    /** Erster Knoten auf einem Level. */
    private MapNode node(int level) {
        return worldMap.nodes(level).getFirst();
    }

    /** Auf Level 1 nicht belegte Spur, dort fehlt der Knoten also auf der Karte. */
    private int freeLane() {
        int lane = 0;
        while (worldMap.node(MapNode.idOf(1, lane)) != null) {
            lane++;
        }
        return lane;
    }

    private Player join() {
        Player player = new Player();
        run(1);
        assertNotNull(player.state);
        assertInstanceOf(Message.Welcome.class, player.received.getFirst());
        return player;
    }

    /** Das Portal steht vier Tiles über dem Startpunkt. */
    private Player joinAtPortal() {
        Player player = join();
        player.buttons = InputButtons.UP;
        run(60);
        player.buttons = 0;
        run(3);
        return player;
    }

    private void run(int ticks) {
        for (int i = 0; i < ticks; i++) {
            for (Player player : players) {
                if (player.visit > 0) {
                    player.send(new Message.Inputs(player.visit, 0, List.of(
                            new Message.Input(++player.sequence, PlayerInput.keys(player.buttons)))));
                }
            }
            server.tick();
            players.forEach(Player::read);
        }
    }
}
