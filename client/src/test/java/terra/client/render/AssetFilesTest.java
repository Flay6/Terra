package terra.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

import terra.shared.data.DataException;
import terra.shared.data.GameData;

class AssetFilesTest {
    @Test
    void everySpriteExistsWithRightSizeAndIsListed() throws IOException {
        String list = Files.readString(Path.of("../assets/ASSETS.md"));
        for (SpriteSheet sheet : SpriteSheet.values()) {
            try (InputStream stream = open("/sprites/" + sheet.fileName())) {
                BufferedImage image = ImageIO.read(stream);
                assertEquals(sheet.width(), image.getWidth(), sheet.fileName());
                assertEquals(sheet.height(), image.getHeight(), sheet.fileName());
            }
            String size = sheet.width() + "x" + sheet.height();
            assertTrue(list.lines().anyMatch(line -> line.contains("`" + sheet.fileName() + "`")
                    && line.contains(size)), sheet.fileName() + " fehlt in ASSETS.md oder hat dort eine andere Größe");
        }
    }

    @Test
    void lightMoodsAreValidAndEveryPlaceHasText() throws IOException {
        LightMoods moods = moods();
        Properties texts = new Properties();
        try (InputStream stream = open("/i18n/texts.properties")) {
            texts.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
        }
        for (String place : moods.placeNames()) {
            assertNotNull(texts.getProperty("place." + place), place);
        }
        assertEquals(6, moods.placeNames().size());
        assertTrue(moods.placeNames().containsAll(GameData.load().worldMap().biomes()));
    }

    @Test
    void lightChangesSmoothlyAllDay() throws IOException {
        LightMoods moods = moods();
        LightMood before = moods.at(23.99);
        for (double hour = 0; hour < 24; hour += 0.02) {
            LightMood now = moods.at(hour);
            for (int i = 0; i < 3; i++) {
                assertEquals(before.ambient()[i], now.ambient()[i], 0.02, "Um " + hour);
                assertEquals(before.sun()[i], now.sun()[i], 0.03, "Um " + hour);
            }
            before = now;
        }
        assertEquals(0, moods.at(12).darkness());
        assertEquals(1, moods.at(0).darkness());
    }

    /** Beim Wechsel zwischen Sonne und Mond springt die Schattenrichtung, das darf niemand sehen. */
    @Test
    void sunIsDarkWhenShadowsChangeDirection() throws IOException {
        for (double hour : new double[] {SunDirection.SUNRISE, SunDirection.SUNSET}) {
            assertEquals(0, moods().at(hour).sun()[0], 0.001);
        }
    }

    @Test
    void rejectsBrokenMoods() {
        for (String json : new String[] {"", "{", "{}", "{\"day\": [], \"places\": {}}",
            "{\"day\": [{\"hour\": 1}, {\"hour\": 2}], \"places\": {}}"}) {
            assertThrows(DataException.class, () -> LightMoods.read(new StringReader(json)), json);
        }
    }

    private static LightMoods moods() throws IOException {
        try (InputStream stream = open("/light/moods.json")) {
            return LightMoods.read(new InputStreamReader(stream, StandardCharsets.UTF_8));
        }
    }

    private static InputStream open(String path) {
        InputStream stream = AssetFilesTest.class.getResourceAsStream(path);
        assertNotNull(stream, path);
        return stream;
    }
}
