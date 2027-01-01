package terra.shared.data;

import terra.shared.core.GameConstants;

/**
 * Geschoss aus {@code data/projectiles.json}. Es fliegt geradeaus, darum reicht jedem Client der Start.
 *
 * @param speed       Pixel pro Sekunde
 * @param range       Flugweite in Pixeln
 * @param radius      Trefferfläche in Pixeln
 * @param blastRadius Umkreis der Explosion beim Aufprall, 0 = keine
 * @param pierces     fliegt durch Gegner hindurch und trifft jeden einmal
 */
public record ProjectileConfig(String id, float speed, float range, float radius, float blastRadius,
                               boolean pierces) {
    public float pixelsPerTick() {
        return speed * GameConstants.TICK_SECONDS;
    }

    public int lifeTicks() {
        return Math.round(range / pixelsPerTick());
    }

    void validate() {
        GameData.requirePresent("projectiles.json: id", id);
        String name = "projectiles.json: " + id;
        // Je Tick höchstens halb so weit wie ein Tile, damit nichts übersprungen wird.
        GameData.requireInRange(name + ".speed", speed, 1, 480);
        GameData.requireInRange(name + ".range", range, 1, 2000);
        GameData.requireInRange(name + ".radius", radius, 1, 32);
        GameData.requireInRange(name + ".blastRadius", blastRadius, 0, 200);
    }
}
