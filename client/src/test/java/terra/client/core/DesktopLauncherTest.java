package terra.client.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Properties;

import org.junit.jupiter.api.Test;

import terra.client.net.GameClient;

class DesktopLauncherTest {
    @Test
    void readsSeed() {
        assertEquals(-42, DesktopLauncher.readSeed(new String[] {"--seed=-42"}));
        assertThrows(IllegalArgumentException.class, () -> DesktopLauncher.readSeed(new String[] {"--seed=abc"}));
        assertThrows(IllegalArgumentException.class, () -> DesktopLauncher.readSeed(new String[] {"--foo"}));
    }

    @Test
    void everyFailureHasText() throws IOException {
        Properties texts = new Properties();
        try (InputStream stream = DesktopLauncherTest.class.getResourceAsStream("/i18n/texts.properties")) {
            texts.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
        }
        for (GameClient.Failure failure : GameClient.Failure.values()) {
            assertTrue(texts.containsKey("failure." + failure.name().toLowerCase(Locale.ROOT)), failure.name());
        }
    }
}
