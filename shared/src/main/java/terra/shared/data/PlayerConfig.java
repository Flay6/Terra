package terra.shared.data;

/**
 * Werte aus {@code data/player.json}.
 *
 * @param speed        Pixel pro Sekunde
 * @param hitboxWidth  Breite der Kollisionsfläche an den Füßen in Pixeln
 * @param hitboxHeight Höhe der Kollisionsfläche an den Füßen in Pixeln
 */
public record PlayerConfig(float speed, float hitboxWidth, float hitboxHeight) {
    void validate() {
        requireInRange("speed", speed, 1, 1000);
        // Breiter als ein Tile würde die Figur nicht mehr durch jede erreichbare Lücke passen.
        requireInRange("hitboxWidth", hitboxWidth, 1, 16);
        requireInRange("hitboxHeight", hitboxHeight, 1, 16);
    }

    private static void requireInRange(String name, float value, float min, float max) {
        if (!(value >= min && value <= max)) {
            throw new DataException("player.json: " + name + " muss zwischen " + min + " und " + max
                    + " liegen, ist aber " + value);
        }
    }
}
