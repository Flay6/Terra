package terra.shared.data;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.function.Function;
import java.util.zip.CRC32;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;

/** Alle aus JSON geladenen und geprüften Spielinhalte. */
public record GameData(PlayerConfig player, WorldConfig world) {
    public static GameData load() {
        return new GameData(open("/data/player.json", GameData::readPlayer),
                open("/data/world.json", GameData::readWorld));
    }

    /** Vergleichswert über alle Werte. Unterschiedliche Daten würden Vorhersage und Server auseinanderlaufen lassen. */
    public int checksum() {
        CRC32 crc = new CRC32();
        crc.update(ByteBuffer.allocate(20)
                .putFloat(player.speed()).putFloat(player.hitboxWidth()).putFloat(player.hitboxHeight())
                .putFloat(world.dayMinutes()).putFloat(world.startHour()).flip());
        return (int) crc.getValue();
    }

    static PlayerConfig readPlayer(Reader reader) {
        PlayerConfig config = parse(reader, "player.json", PlayerConfig.class);
        config.validate();
        return config;
    }

    static WorldConfig readWorld(Reader reader) {
        WorldConfig config = parse(reader, "world.json", WorldConfig.class);
        config.validate();
        return config;
    }

    static void requireInRange(String name, float value, float min, float max) {
        if (!(value >= min && value <= max)) {
            throw new DataException(name + " muss zwischen " + min + " und " + max + " liegen, ist aber " + value);
        }
    }

    private static <T> T open(String path, Function<Reader, T> parser) {
        try (InputStream stream = GameData.class.getResourceAsStream(path)) {
            if (stream == null) {
                throw new DataException("Datei fehlt: " + path);
            }
            return parser.apply(new InputStreamReader(stream, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new DataException("Datei nicht lesbar: " + path, e);
        }
    }

    private static <T> T parse(Reader reader, String name, Class<T> type) {
        T config;
        try {
            config = new Gson().fromJson(reader, type);
        } catch (JsonParseException | NumberFormatException e) {
            throw new DataException(name + " ist kein gültiges JSON", e);
        }
        if (config == null) {
            throw new DataException(name + " ist leer");
        }
        return config;
    }
}
