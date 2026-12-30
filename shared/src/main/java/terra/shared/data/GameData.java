package terra.shared.data;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;

/** Alle aus JSON geladenen und geprüften Spielinhalte. */
public record GameData(PlayerConfig player) {
    public static GameData load() {
        String path = "/data/player.json";
        try (InputStream stream = GameData.class.getResourceAsStream(path)) {
            if (stream == null) {
                throw new DataException("Datei fehlt: " + path);
            }
            return new GameData(readPlayer(new InputStreamReader(stream, StandardCharsets.UTF_8)));
        } catch (IOException e) {
            throw new DataException("Datei nicht lesbar: " + path, e);
        }
    }

    /** Vergleichswert über alle Werte. Unterschiedliche Daten würden Vorhersage und Server auseinanderlaufen lassen. */
    public int checksum() {
        CRC32 crc = new CRC32();
        crc.update(ByteBuffer.allocate(12)
                .putFloat(player.speed()).putFloat(player.hitboxWidth()).putFloat(player.hitboxHeight()).flip());
        return (int) crc.getValue();
    }

    static PlayerConfig readPlayer(Reader reader) {
        PlayerConfig config;
        try {
            config = new Gson().fromJson(reader, PlayerConfig.class);
        } catch (JsonParseException | NumberFormatException e) {
            throw new DataException("player.json ist kein gültiges JSON", e);
        }
        if (config == null) {
            throw new DataException("player.json ist leer");
        }
        config.validate();
        return config;
    }
}
