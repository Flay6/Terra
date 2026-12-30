package terra.shared.data;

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

    private static void reject(String json) {
        assertThrows(DataException.class, () -> GameData.readPlayer(new StringReader(json)));
    }
}
