package terra.shared.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

class ServerAddressTest {
    @Test
    void parsesAddresses() {
        assertEquals(new ServerAddress("192.168.0.5", 47800), ServerAddress.parse(" 192.168.0.5 "));
        assertEquals(new ServerAddress("mein-pc", 5000), ServerAddress.parse("mein-pc:5000"));
        assertEquals(new ServerAddress("::1", 47800), ServerAddress.parse("::1"));
        assertEquals(new ServerAddress("::1", 5000), ServerAddress.parse("[::1]:5000"));
        assertEquals("[::1]:5000", new ServerAddress("::1", 5000).toString());
    }

    @Test
    void rejectsInvalidAddresses() {
        for (String text : List.of("", ":5000", "a b", "host:", "host:0", "host:65536", "host:x", "[::1", "[::1]x")) {
            assertThrows(IllegalArgumentException.class, () -> ServerAddress.parse(text), text);
        }
    }

    @Test
    void duplicateNamesGetNumbers() {
        assertEquals("Anna", PlayerNames.unique("Anna", Set.of("Ben")));
        assertEquals("Anna-3", PlayerNames.unique("Anna", Set.of("Anna", "Anna-2")));
        String longName = PlayerNames.unique("1234567890123456", Set.of("1234567890123456"));
        assertEquals("12345678901234-2", longName);
        assertTrue(PlayerNames.isValid(longName));
    }
}
