package terra.client.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import terra.client.net.GameClient;
import terra.client.net.Identity;
import terra.client.net.GameClient.Status;
import terra.server.core.GameServer;
import terra.shared.core.GameConstants;
import terra.shared.data.GameData;
import terra.shared.entity.PlayerState;
import terra.shared.net.MemoryConnection;
import terra.shared.net.Message;
import terra.shared.net.SimulatedConnection;
import terra.shared.net.SimulatedConnection.Conditions;

/** Vier Clients spielen selbstständig zusammen und kämpfen mit allen Waffen. */
class CoopFightTest {
    private static final GameData DATA = GameData.load();
    private static final int MINUTES = 4;

    private long nanos;

    private record Result(int kills, int ownHits, int suffered, int downs, Set<Integer> attackers, int corrections) {
    }

    @Test
    void singlePlayerFightsWithoutCorrections() {
        Result result = play(1, Conditions.PERFECT);
        assertTrue(result.kills() > 5, result.toString());
        assertEquals(0, result.corrections(), result.toString());
    }

    @Test
    void fourPlayersFightOnPerfectLine() {
        Result result = play(4, Conditions.PERFECT);
        assertTrue(result.kills() > 15, result.toString());
        assertEquals(4, result.attackers().size(), result.toString());
        // Nur das Umfallen selbst und die Rückkehr zum Startpunkt kann der Client nicht vorhersagen.
        assertTrue(result.corrections() <= 2 * result.downs(), result.toString());
    }

    /** Vorgabe der Projektanweisung: bis 150 ms Ping und 2 % Verlust gut spielbar. */
    @Test
    void fourPlayersFightOnBadLine() {
        Result result = play(4, new Conditions(150, 20, 2));
        assertTrue(result.kills() > 60, result.toString());
        assertEquals(4, result.attackers().size(), result.toString());
        assertTrue(result.corrections() < 4 * MINUTES * 5, result.toString());
    }

    private Result play(int count, Conditions conditions) {
        GameServer server = new GameServer(7, DATA);
        List<GameClient> clients = new ArrayList<>();
        List<DemoPlayer> bots = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            MemoryConnection.Pair pair = MemoryConnection.createPair();
            server.accept(pair.server());
            SimulatedConnection connection = new SimulatedConnection(pair.client(), () -> nanos, i);
            connection.setConditions(conditions);
            GameClient client = new GameClient(connection, DATA, "Test", Identity.create());
            clients.add(client);
            bots.add(new DemoPlayer(client, DATA, i));
        }
        int kills = 0;
        int hits = 0;
        int suffered = 0;
        int downs = 0;
        Set<Integer> attackers = new HashSet<>();
        for (int tick = 0; tick < MINUTES * 60 * GameConstants.TICKS_PER_SECOND; tick++) {
            nanos += GameConstants.TICK_NANOS;
            for (int i = 0; i < count; i++) {
                GameClient client = clients.get(i);
                client.tick(bots.get(i).next());
                for (Message.Hit hit : client.drainHits()) {
                    int self = client.self().playerId();
                    if (hit.onEnemy() && hit.sourceId() == self) {
                        hits++;
                        kills += hit.lethal() ? 1 : 0;
                        attackers.add(self);
                    } else if (!hit.onEnemy() && hit.targetId() == self) {
                        suffered++;
                        downs += hit.lethal() ? 1 : 0;
                    }
                }
                if (client.status() == Status.PLAYING) {
                    PlayerState state = client.prediction().state();
                    assertTrue(state.health() >= 0 && state.health() <= DATA.player().health());
                    client.shots(0);
                    client.drainImpacts();
                }
            }
            server.tick();
        }
        clients.forEach(client -> assertEquals(Status.PLAYING, client.status(), () -> "" + client.failure()));
        return new Result(kills, hits, suffered, downs, attackers,
                clients.stream().mapToInt(client -> client.prediction().corrections()).sum());
    }
}
