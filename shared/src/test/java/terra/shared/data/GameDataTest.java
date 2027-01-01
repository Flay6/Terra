package terra.shared.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;

import org.junit.jupiter.api.Test;

class GameDataTest {
    @Test
    void bundledDataIsValid() {
        assertTrue(GameData.load().player().speed() > 0);
    }

    @Test
    void rejectsBrokenData() {
        reject("");
        reject("{");
        reject("{\"speed\": \"schnell\"}");
        reject("{\"speed\": 90, \"hitboxWidth\": 10}");
        reject("{\"speed\": 90, \"hitboxWidth\": 17, \"hitboxHeight\": 6}");
        reject("{\"speed\": -90, \"hitboxWidth\": 10, \"hitboxHeight\": 6}");
    }

    @Test
    void clockFollowsServerTicks() {
        WorldConfig world = GameData.readWorld(new StringReader("{\"dayMinutes\": 24, \"startHour\": 23}"));
        assertEquals(23, world.hourAt(0), 1e-6);
        assertEquals(0.5, world.hourAt(90 * 60), 1e-4);
        assertEquals(23, world.hourAt(24 * 60 * 60), 1e-4);
        assertThrows(DataException.class,
                () -> GameData.readWorld(new StringReader("{\"dayMinutes\": 0, \"startHour\": 8}")));
    }

    private static void reject(String json) {
        assertThrows(DataException.class, () -> GameData.readPlayer(new StringReader(json)));
    }
}
