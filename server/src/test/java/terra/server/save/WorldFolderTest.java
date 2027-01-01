package terra.server.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import terra.server.save.SaveException.Problem;
import terra.shared.base.BaseState;
import terra.shared.base.Resources;
import terra.shared.world.MapNode;

class WorldFolderTest {
    private static final WorldSave FRESH = new WorldSave(-42, 1, List.of(),
            new BaseState(List.of(1, 0, 0, 1, 0, 0), Resources.NONE), 0);
    private static final WorldSave PLAYED = new WorldSave(-42, 1, List.of(MapNode.idOf(1, 0), MapNode.idOf(10_000, 6)),
            new BaseState(List.of(1, 2, 3, 4, 5, 10), new Resources(7, Resources.MAX, 0, 9)), 12_345);
    private static final CharacterSave ANNA = new CharacterSave(new UUID(1, 2), "abc=", "Änne", "bow",
            Resources.MAX, 3);

    @TempDir
    Path home;
    private Worlds worlds;
    private Path world;

    @BeforeEach
    void setUp() {
        worlds = new Worlds(home);
        world = home.resolve("worlds/eins");
    }

    @Test
    void everythingComesBack() throws SaveException {
        try (WorldFolder folder = worlds.open("eins", FRESH)) {
            assertEquals(FRESH, folder.world());
            assertNull(folder.loadCharacter(ANNA.id()));
            folder.save(PLAYED, List.of(ANNA));
        }
        assertTrue(worlds.exists("eins"));
        assertFalse(worlds.exists("zwei"));
        assertEquals(PLAYED, worlds.peek("eins"));
        try (WorldFolder folder = worlds.open("eins", FRESH)) {
            assertEquals(PLAYED, folder.world());
            assertEquals(ANNA, folder.loadCharacter(ANNA.id()));
        }
    }

    @Test
    void reportsResultOfSaving() throws Exception {
        try (WorldFolder folder = worlds.open("eins", FRESH)) {
            assertNull(folder.pollResult());
            folder.save(PLAYED, List.of());
            assertTrue(waitForResult(folder));
            // Ein Ordner anstelle der Datei lässt sich nicht ersetzen.
            Files.delete(world.resolve("world.json"));
            Files.createDirectories(world.resolve("world.json/im-weg"));
            folder.save(PLAYED, List.of());
            assertFalse(waitForResult(folder));
        }
    }

    @Test
    void damagedFileIsReplacedByItsBackup() throws Exception {
        save(PLAYED);
        save(FRESH);
        Path file = world.resolve("world.json");
        Files.writeString(file, Files.readString(file).substring(0, 60));
        try (WorldFolder folder = worlds.open("eins", FRESH)) {
            assertEquals(PLAYED, folder.world());
            assertTrue(Files.exists(world.resolve("world.json.broken")), "bleibt zur Ansicht liegen");
            folder.save(FRESH, List.of());
        }
        assertEquals(FRESH, worlds.peek("eins"));
        // Die gute Sicherung darf dabei nicht durch die kaputte Datei ersetzt worden sein.
        Files.delete(file);
        assertEquals(PLAYED, worlds.peek("eins"));
    }

    @Test
    void brokenWorldIsRefusedAndKept() throws Exception {
        save(PLAYED);
        Files.deleteIfExists(world.resolve("world.json.bak"));
        Path file = world.resolve("world.json");
        String good = Files.readString(file);
        for (String[] change : new String[][] {{"\"storage\": 4", "\"storage\": 11"}, {"\"wood\": 7", "\"holz\": 7"},
            {"\"freeLevel\": 1", "\"freeLevel\": 0"}, {"\"version\": 1", "\"version\": 0"},
            {"\"generatorVersion\": 1", "\"generatorVersion\": 2"}, {"\"clock\": 12345", "\"clock\": -1"},
            {"\"seed\": -42,", ""}, {"{", "["}}) {
            assertTrue(good.contains(change[0]), change[0]);
            String broken = good.replaceFirst(java.util.regex.Pattern.quote(change[0]), change[1]);
            Files.writeString(file, broken);
            assertProblem(Problem.BROKEN);
            assertEquals(broken, Files.readString(file));
        }
        Files.delete(file);
        Files.createDirectories(world.resolve("characters"));
        assertProblem(Problem.BROKEN);
    }

    /** Ein älteres Spiel darf einen neueren Stand nicht durch dessen Sicherung ersetzen. */
    @Test
    void newerVersionIsRefused() throws Exception {
        save(PLAYED);
        save(FRESH);
        Path file = world.resolve("world.json");
        String newer = Files.readString(file).replace("\"version\": 1", "\"version\": 2");
        Files.writeString(file, newer);
        assertProblem(Problem.NEWER_VERSION);
        assertEquals(newer, Files.readString(file));
    }

    @Test
    void brokenOrForeignCharacterIsRefused() throws Exception {
        try (WorldFolder folder = worlds.open("eins", FRESH)) {
            folder.save(FRESH, List.of(ANNA));
            assertTrue(waitForResult(folder));
            Path file = world.resolve("characters").resolve(ANNA.id() + ".json");
            String good = Files.readString(file);
            Files.copy(file, file.resolveSibling(new UUID(3, 4) + ".json"));
            assertThrows(SaveException.class, () -> folder.loadCharacter(new UUID(3, 4)));
            Files.writeString(file, good.replace("\"potions\": 3", "\"potions\": -3"));
            assertEquals(Problem.BROKEN,
                    assertThrows(SaveException.class, () -> folder.loadCharacter(ANNA.id())).problem());
        }
    }

    @Test
    void worldCanOnlyBeOpenedOnce() throws SaveException {
        try (WorldFolder folder = worlds.open("eins", FRESH)) {
            assertProblem(Problem.IN_USE);
            assertEquals(Problem.IN_USE, assertThrows(SaveException.class, () -> worlds.delete("eins")).problem());
            assertEquals(FRESH, folder.world());
        }
        worlds.open("eins", FRESH).close();
    }

    @Test
    void deletingRemovesOnlySaves() throws Exception {
        save(PLAYED);
        save(PLAYED);
        worlds.delete("eins");
        assertFalse(Files.exists(world));

        save(PLAYED);
        Files.writeString(world.resolve("notizen.txt"), "meins");
        worlds.delete("eins");
        assertFalse(worlds.exists("eins"));
        assertEquals("meins", Files.readString(world.resolve("notizen.txt")));
    }

    @Test
    void namesCannotLeaveTheFolder() {
        for (String id : List.of("", "..", "a/b", "a\\b", "A", "-a", "x".repeat(33))) {
            assertFalse(Worlds.isValidId(id), id);
            assertThrows(IllegalArgumentException.class, () -> worlds.exists(id));
        }
    }

    private void save(WorldSave save) throws SaveException {
        try (WorldFolder folder = worlds.open("eins", FRESH)) {
            folder.save(save, List.of(ANNA));
        }
    }

    private void assertProblem(Problem problem) {
        assertEquals(problem, assertThrows(SaveException.class, () -> worlds.open("eins", FRESH)).problem());
    }

    private static boolean waitForResult(WorldFolder folder) throws InterruptedException {
        for (int i = 0; i < 500; i++) {
            Boolean result = folder.pollResult();
            if (result != null) {
                return result;
            }
            Thread.sleep(10);
        }
        throw new AssertionError("Kein Ergebnis");
    }
}
