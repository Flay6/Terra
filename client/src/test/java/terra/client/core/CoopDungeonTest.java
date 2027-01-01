package terra.client.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import terra.client.net.GameClient;
import terra.client.net.Identity;
import terra.server.core.GameServer;
import terra.shared.base.Resources;
import terra.shared.core.GameConstants;
import terra.shared.data.GameData;
import terra.shared.entity.PlayerInput;
import terra.shared.net.DungeonResult;
import terra.shared.net.MemoryConnection;
import terra.shared.net.Message;
import terra.shared.net.SimulatedConnection;
import terra.shared.net.SimulatedConnection.Conditions;
import terra.shared.world.MapNode;
import terra.shared.world.MapProgress.Status;

/** Selbstständige Clients brechen gemeinsam auf, spielen ganze Dungeons und kommen zurück. */
class CoopDungeonTest {
    private static final GameData DATA = GameData.load();
    private static final int MAX_MINUTES = 12;

    private long nanos;

    @Test
    void singlePlayerCompletesDungeon() {
        List<Message.DungeonEnded> results = play(1, 1, Conditions.PERFECT);
        assertTrue(results.stream().anyMatch(result -> result.result() == DungeonResult.COMPLETED), results.toString());
    }

    @Test
    void fourPlayersCompleteDungeon() {
        List<Message.DungeonEnded> results = play(4, 1, Conditions.PERFECT);
        assertEquals(DungeonResult.COMPLETED, results.getLast().result(), results.toString());
    }

    /** Vorgabe der Projektanweisung: bis 150 ms Ping und 2 % Verlust gut spielbar. */
    @Test
    void fourPlayersCompleteDungeonOnBadLine() {
        List<Message.DungeonEnded> results = play(4, 1, new Conditions(150, 20, 2));
        assertEquals(DungeonResult.COMPLETED, results.getLast().result(), results.toString());
    }

    /** Viel zu schwer: Die ganze Gruppe verliert und steht danach wieder in der Basis. */
    @Test
    void defeatedGroupReturnsToBase() {
        List<Message.DungeonEnded> results = play(4, 100, Conditions.PERFECT);
        assertEquals(DungeonResult.DEFEATED, results.getFirst().result(), results.toString());
    }

    /** Alle sehen dieselben Rohstoffe, und bei einer Niederlage fehlt die Hälfte. */
    private static void checkLoot(GameClient client, Message.DungeonEnded first) {
        Message.DungeonEnded own = client.lastResult();
        assertEquals(first.found(), own.found());
        assertEquals(first.stored(), own.stored());
        assertEquals(first.lost(), own.lost());
        if (own.result() == DungeonResult.DEFEATED) {
            assertEquals(own.found().each(amount -> amount / 2), own.lost());
        } else {
            assertEquals(Resources.NONE, own.lost());
            assertTrue(own.found().wood() > 0 && own.found().stone() > 0 && own.gold() > 0, own.toString());
        }
        assertTrue(client.purse().gold() >= own.gold(), own.toString());
        assertTrue(client.base().stock().covers(own.stored()), own.toString());
        assertEquals(Resources.NONE, client.haul());
    }

    /** Spielt, bis ein Dungeon geschafft ist oder auf Level 100 der erste verloren. */
    private List<Message.DungeonEnded> play(int count, int level, Conditions conditions) {
        GameServer server = new GameServer(7, DATA, level);
        List<GameClient> clients = new ArrayList<>();
        List<DemoPlayer> bots = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            MemoryConnection.Pair pair = MemoryConnection.createPair();
            server.accept(pair.server());
            SimulatedConnection connection = new SimulatedConnection(pair.client(), () -> nanos, i);
            connection.setConditions(conditions);
            GameClient client = new GameClient(connection, DATA, "Test", Identity.create());
            clients.add(client);
            bots.add(new DemoPlayer(client, DATA, i, level));
        }
        List<Message.DungeonEnded> results = new ArrayList<>();
        Message.DungeonEnded seen = null;
        for (int tick = 0; tick < MAX_MINUTES * 60 * GameConstants.TICKS_PER_SECOND; tick++) {
            nanos += GameConstants.TICK_NANOS;
            for (int i = 0; i < count; i++) {
                GameClient client = clients.get(i);
                client.tick(bots.get(i).next());
                client.drainHits();
                client.drainImpacts();
                client.drainTileChanges();
            }
            server.tick();
            Message.DungeonEnded last = clients.getFirst().lastResult();
            if (last != seen) {
                seen = last;
                results.add(last);
                if (last.result() == DungeonResult.COMPLETED || level == 100) {
                    break;
                }
            }
        }
        assertTrue(!results.isEmpty(), "Kein Dungeon beendet");
        // Die Nachricht ist bei schlechter Leitung nicht bei allen gleichzeitig da.
        for (int tick = 0; tick < 60; tick++) {
            nanos += GameConstants.TICK_NANOS;
            clients.forEach(client -> client.tick(PlayerInput.NONE));
            server.tick();
        }
        MapNode target = clients.getFirst().worldMap().nodes(level).getFirst();
        boolean completed = results.getLast().result() == DungeonResult.COMPLETED;
        for (GameClient client : clients) {
            assertEquals(GameClient.Status.PLAYING, client.status(), () -> "" + client.failure());
            assertNull(client.dungeon());
            assertEquals(MapNode.BASE, client.progress().activeNode());
            assertEquals(results.getLast().result(), client.lastResult().result());
            assertEquals(target.id(), client.lastResult().node());
            checkLoot(client, results.getLast());
            assertEquals(completed ? List.of(target.id()) : List.of(), client.mapProgress().completed());
            for (MapNode neighbor : client.worldMap().nodes(level + 1)) {
                assertEquals(completed && target.next().contains(neighbor.id()) ? Status.OPEN : Status.LOCKED,
                        client.mapProgress().status(client.worldMap(), neighbor));
            }
        }
        return results;
    }
}
