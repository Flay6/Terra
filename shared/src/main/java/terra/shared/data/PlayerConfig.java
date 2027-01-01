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
        GameData.requireInRange("player.json: speed", speed, 1, 1000);
        // Breiter als ein Tile würde die Figur nicht mehr durch jede erreichbare Lücke passen.
        GameData.requireInRange("player.json: hitboxWidth", hitboxWidth, 1, 16);
        GameData.requireInRange("player.json: hitboxHeight", hitboxHeight, 1, 16);
    }
}
