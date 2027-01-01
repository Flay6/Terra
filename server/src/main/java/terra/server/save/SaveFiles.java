package terra.server.save;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.function.Function;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

import terra.server.save.SaveException.Problem;

/**
 * Sicheres Schreiben und Lesen einzelner Dateien. Geschrieben wird erst daneben, dann ersetzt. Der vorige
 * Stand bleibt als Sicherung liegen und springt ein, wenn die Datei beschädigt ist.
 */
final class SaveFiles {
    static final String BACKUP = ".bak";
    static final String TEMPORARY = ".tmp";
    static final String BROKEN = ".broken";
    private static final String VERSION = "version";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private SaveFiles() {
    }

    static boolean exists(Path file) {
        return Files.exists(file) || Files.exists(with(file, BACKUP));
    }

    static Path with(Path file, String suffix) {
        return file.resolveSibling(file.getFileName() + suffix);
    }

    static void write(Path file, int version, Object content) throws IOException {
        JsonObject json = new JsonObject();
        json.addProperty(VERSION, version);
        GSON.toJsonTree(content).getAsJsonObject().entrySet()
                .forEach(entry -> json.add(entry.getKey(), entry.getValue()));
        Path temporary = with(file, TEMPORARY);
        try (FileChannel out = FileChannel.open(temporary, StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                StandardOpenOption.TRUNCATE_EXISTING)) {
            ByteBuffer bytes = ByteBuffer.wrap(GSON.toJson(json).getBytes(StandardCharsets.UTF_8));
            while (bytes.hasRemaining()) {
                out.write(bytes);
            }
            // Ohne das könnte nach einem Stromausfall eine leere Datei an die Stelle der alten treten.
            out.force(true);
        }
        if (Files.exists(file)) {
            Path nextBackup = with(file, BACKUP + TEMPORARY);
            Files.copy(file, nextBackup, StandardCopyOption.REPLACE_EXISTING);
            replace(nextBackup, with(file, BACKUP));
        }
        replace(temporary, file);
    }

    /**
     * Liest eine Datei oder ihre Sicherung.
     *
     * @param reader wandelt den Inhalt um und wirft bei ungültigen Werten eine {@link RuntimeException}
     */
    static <T> T read(Path file, int version, Function<JsonObject, T> reader) throws SaveException {
        SaveException failure = null;
        if (Files.exists(file)) {
            try {
                return readOne(file, version, reader);
            } catch (SaveException e) {
                if (e.problem() != Problem.BROKEN) {
                    throw e;
                }
                failure = e;
            }
        }
        Path backup = with(file, BACKUP);
        if (!Files.exists(backup)) {
            throw failure != null ? failure
                    : new SaveException(Problem.BROKEN, file.getFileName() + " fehlt", null);
        }
        T result = readOne(backup, version, reader);
        if (failure != null) {
            // Zur Seite legen, sonst würde das nächste Speichern die gute Sicherung damit überschreiben.
            try {
                replace(file, with(file, BROKEN));
            } catch (IOException e) {
                throw new SaveException(Problem.NO_ACCESS, file + " lässt sich nicht verschieben", e);
            }
        }
        return result;
    }

    private static <T> T readOne(Path file, int version, Function<JsonObject, T> reader) throws SaveException {
        String text;
        try {
            text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new SaveException(Problem.NO_ACCESS, file + " ist nicht lesbar", e);
        }
        int found;
        JsonObject json;
        try {
            json = GSON.fromJson(text, JsonObject.class);
            found = json.get(VERSION).getAsInt();
        } catch (RuntimeException e) {
            throw new SaveException(Problem.BROKEN, file + " ist beschädigt", e);
        }
        if (found > version) {
            throw new SaveException(Problem.NEWER_VERSION, file + " hat Version " + found, null);
        }
        try {
            if (found < 1) {
                throw new JsonParseException("Ungültige Version: " + found);
            }
            return reader.apply(json);
        } catch (RuntimeException e) {
            throw new SaveException(Problem.BROKEN, file + " enthält ungültige Werte", e);
        }
    }

    static <T> T convert(JsonObject json, Class<T> type) {
        return GSON.fromJson(json, type);
    }

    private static void replace(Path from, Path to) throws IOException {
        try {
            Files.move(from, to, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
