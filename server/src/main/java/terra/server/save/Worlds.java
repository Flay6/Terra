package terra.server.save;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import terra.server.save.SaveException.Problem;

/** Alle Welten im Spielordner, jede in einem eigenen Unterordner. */
public final class Worlds {
    private static final Pattern ID = Pattern.compile("[a-z0-9][a-z0-9-]{0,31}");

    private final Path folder;

    public Worlds(Path home) {
        folder = home.resolve("worlds");
    }

    /** Spielordner des angemeldeten Benutzers. */
    public static Path defaultHome() {
        return Path.of(System.getProperty("user.home"), ".terra");
    }

    public static boolean isValidId(String id) {
        return ID.matcher(id).matches();
    }

    public boolean exists(String id) {
        return SaveFiles.exists(folderOf(id).resolve(WorldFolder.WORLD));
    }

    /** Liest eine Welt nur zur Anzeige, ohne sie zu öffnen. */
    public WorldSave peek(String id) throws SaveException {
        return WorldFolder.read(folderOf(id));
    }

    /**
     * Öffnet eine Welt zum Spielen. Gibt es sie noch nicht, entsteht sie aus {@code fresh}.
     *
     * @throws SaveException wenn sie beschädigt, zu neu oder schon geöffnet ist
     */
    public WorldFolder open(String id, WorldSave fresh) throws SaveException {
        return WorldFolder.open(folderOf(id), fresh);
    }

    /** Löscht eine Welt mit allen Charakteren endgültig. Fremde Dateien im Ordner bleiben liegen. */
    public void delete(String id) throws SaveException {
        Path world = folderOf(id);
        Path characters = world.resolve(WorldFolder.CHARACTERS);
        try {
            // Nimmt die Sperre, damit niemand eine gerade gespielte Welt löscht.
            WorldFolder.lock(world).close();
            List<Path> files = new ArrayList<>(saves(characters));
            files.addAll(saves(world));
            files.add(world.resolve(WorldFolder.LOCK));
            for (Path file : files) {
                Files.deleteIfExists(file);
            }
            for (Path directory : List.of(characters, world)) {
                if (Files.isDirectory(directory) && isEmpty(directory)) {
                    Files.delete(directory);
                }
            }
        } catch (IOException e) {
            throw new SaveException(Problem.NO_ACCESS, world + " lässt sich nicht löschen", e);
        }
    }

    private static List<Path> saves(Path directory) throws IOException {
        List<Path> files = new ArrayList<>();
        if (Files.isDirectory(directory)) {
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(directory, "*.json*")) {
                stream.forEach(files::add);
            }
        }
        return files;
    }

    private static boolean isEmpty(Path directory) throws IOException {
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(directory)) {
            return !stream.iterator().hasNext();
        }
    }

    private Path folderOf(String id) {
        if (!isValidId(id)) {
            throw new IllegalArgumentException("Ungültiger Weltname: " + id);
        }
        return folder.resolve(id);
    }
}
