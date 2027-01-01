package terra.client.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

import org.junit.jupiter.api.Test;

import terra.client.core.LaunchOptions.Mode;
import terra.client.net.GameClient;
import terra.client.render.Effect;
import terra.client.render.MapArt;
import terra.client.render.Quality;
import terra.client.ui.MainMenu;
import terra.server.save.SaveException;
import terra.shared.base.BaseRules;
import terra.shared.base.BuildingType;
import terra.shared.base.Resource;
import terra.shared.data.GameData;
import terra.shared.net.DungeonResult;
import terra.shared.world.MapProgress;
import terra.shared.world.NodeType;
import terra.shared.net.ServerAddress;

class LaunchOptionsTest {
    @Test
    void readsOptions() {
        assertEquals(Mode.MENU, parse().mode());
        LaunchOptions host = parse("--host=5000", "--seed=-42", "--name=Jörg", "--window=640x360+20+40",
                "--quality=low", "--level=12", "--home=spiel", "--world=3");
        assertEquals(new LaunchOptions(Mode.HOST, new ServerAddress("127.0.0.1", 47800), 5000, -42L, 12, "Jörg",
                Path.of("spiel"), 3, new LaunchOptions.Window(640, 360, 20, 40), Quality.LOW, null), host);
        assertEquals(47800, parse("--host").port());
        LaunchOptions join = parse("--join=192.168.0.5");
        assertEquals(Mode.JOIN, join.mode());
        assertEquals(new ServerAddress("192.168.0.5", 47800), join.address());
    }

    @Test
    void rejectsInvalidOptions() {
        for (String option : List.of("--seed=abc", "--seed", "--foo", "--join", "--join=", "--host=0", "--name=",
                "--window=640", "--quality=ultra", "--benchmark", "--level", "--level=0", "--home", "--world=1", "42")) {
            assertThrows(IllegalArgumentException.class, () -> parse(option), option);
        }
        assertThrows(IllegalArgumentException.class, () -> parse("--host", "--single"));
        for (String world : List.of("0", "6", "a", "")) {
            assertThrows(IllegalArgumentException.class, () -> parse("--single", "--world=" + world), world);
        }
    }

    @Test
    void menuEditsFieldsAndFiltersInput() {
        MainMenu menu = new MainMenu("Anna", "127.0.0.1");
        menu.type("x");
        assertEquals("Anna", menu.name());
        menu.move(-1);
        menu.type(" <B>\n2");
        assertEquals("Anna B2", menu.name());
        menu.move(-2);
        assertEquals(MainMenu.Item.ADDRESS, menu.selected());
        menu.backspace();
        menu.type("5:4 7\n");
        assertEquals("127.0.0.5:47", menu.address());
    }

    @Test
    void everyFailureAndGraphicsOptionHasText() throws IOException {
        Properties texts = new Properties();
        try (InputStream stream = LaunchOptionsTest.class.getResourceAsStream("/i18n/texts.properties")) {
            texts.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
        }
        for (GameClient.Failure failure : GameClient.Failure.values()) {
            assertTrue(texts.containsKey("failure." + failure.name().toLowerCase(Locale.ROOT)), failure.name());
        }
        for (BuildingType type : BuildingType.values()) {
            for (String key : List.of("building." + type.id(), "building." + type.id() + ".info",
                    "effect_of." + type.id())) {
                assertTrue(texts.containsKey(key), key);
            }
        }
        for (Resource resource : Resource.values()) {
            assertTrue(texts.containsKey("resource." + resource.id()), resource.id());
        }
        for (BaseRules.Obstacle obstacle : BaseRules.Obstacle.values()) {
            assertTrue(texts.containsKey("obstacle." + obstacle.name().toLowerCase(Locale.ROOT)), obstacle.name());
        }
        for (SaveException.Problem problem : SaveException.Problem.values()) {
            assertTrue(texts.containsKey("save." + problem.name().toLowerCase(Locale.ROOT)), problem.name());
        }
        for (Effect effect : Effect.values()) {
            assertTrue(texts.containsKey("effect." + effect.name().toLowerCase(Locale.ROOT)), effect.name());
        }
        for (Quality quality : Quality.values()) {
            assertTrue(texts.containsKey("quality." + quality.name().toLowerCase(Locale.ROOT)), quality.name());
        }
        for (DungeonResult result : DungeonResult.values()) {
            assertTrue(texts.containsKey("result." + result.name().toLowerCase(Locale.ROOT)), result.name());
        }
        for (String biome : GameData.load().worldMap().biomes()) {
            assertTrue(texts.containsKey("biome." + biome), biome);
            assertTrue(MapArt.BIOMES.contains(biome), biome);
        }
        for (NodeType type : NodeType.values()) {
            assertTrue(texts.containsKey("node." + type.name().toLowerCase(Locale.ROOT)), type.name());
            assertTrue(texts.containsKey("node." + type.name().toLowerCase(Locale.ROOT) + ".info"), type.name());
        }
        for (MapProgress.Status status : MapProgress.Status.values()) {
            assertTrue(texts.containsKey("map.status." + status.name().toLowerCase(Locale.ROOT)), status.name());
        }
    }

    private static LaunchOptions parse(String... arguments) {
        return LaunchOptions.parse(arguments);
    }
}
