package terra.client.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import terra.server.core.GameServer;
import terra.server.save.SaveException;
import terra.server.save.SaveException.Problem;
import terra.server.save.Worlds;
import terra.shared.data.GameData;

class WorldMenuTest {
    @TempDir
    private Path home;

    @Test
    void showsAndDeletesWorlds() throws SaveException {
        Worlds worlds = new Worlds(home);
        worlds.open(WorldMenu.idOf(2), GameServer.newWorld(42, GameData.load(), 1)).close();
        WorldMenu menu = new WorldMenu(worlds, 1);
        assertTrue(menu.slot().isEmpty());
        menu.askDelete();
        assertFalse(menu.isConfirming());
        menu.move(1);
        assertEquals(2, menu.number());
        assertEquals(42, menu.slot().save().seed());

        // Ohne Nachfrage passiert nichts, und während der Nachfrage wechselt die Auswahl nicht.
        menu.delete();
        assertTrue(worlds.exists(WorldMenu.idOf(2)));
        menu.askDelete();
        menu.move(1);
        assertFalse(menu.selectAt(245));
        assertEquals(2, menu.number());
        menu.cancelDelete();
        menu.delete();
        assertTrue(worlds.exists(WorldMenu.idOf(2)));
        menu.askDelete();
        menu.delete();
        assertFalse(worlds.exists(WorldMenu.idOf(2)));
        assertTrue(menu.slot().isEmpty());
    }

    @Test
    void brokenWorldIsMarked() throws IOException {
        Path folder = Files.createDirectories(home.resolve("worlds").resolve(WorldMenu.idOf(1)));
        Files.writeString(folder.resolve("world.json"), "kaputt");
        WorldMenu menu = new WorldMenu(new Worlds(home), 1);
        assertEquals(Problem.BROKEN, menu.slot().problem());
        assertFalse(menu.slot().isEmpty());
    }

    @Test
    void mouseHitsTheRightLine() {
        WorldMenu menu = new WorldMenu(new Worlds(home), 1);
        for (int i = 0; i < WorldMenu.SLOTS; i++) {
            assertTrue(menu.selectAt(250 - i * 26 - 8));
            assertEquals(i + 1, menu.number());
        }
        assertFalse(menu.selectAt(300));
        assertFalse(menu.selectAt(100));
    }
}
