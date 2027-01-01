package terra.shared.entity;

import terra.shared.core.Angles;
import terra.shared.data.ProjectileConfig;

/**
 * Start eines Geschosses. Es fliegt geradeaus, darum rechnet jeder Client den Ort selbst aus.
 *
 * @param type      Stelle in projectiles.json
 * @param startX    Startpunkt, gerundet auf Achtelpixel
 * @param spawnTick Server-Tick des Schusses
 * @param owner     Platz des Schützen oder {@link #ENEMY}
 * @param sequence  Nummer der Eingabe, die den Schuss ausgelöst hat, bei Gegnern 0
 */
public record ProjectileState(int type, float startX, float startY, int aim, int spawnTick, int owner, int sequence) {
    public static final int ENEMY = -1;

    public boolean isHostile() {
        return owner == ENEMY;
    }

    public float xAt(ProjectileConfig config, float age) {
        return startX + Angles.cos(aim) * config.pixelsPerTick() * age;
    }

    public float yAt(ProjectileConfig config, float age) {
        return startY + Angles.sin(aim) * config.pixelsPerTick() * age;
    }
}
