package terra.shared.data;

/**
 * Gegnertyp aus {@code data/enemies.json}. Die Stelle in der Liste ist seine Nummer im Netzwerkformat.
 *
 * @param bodyRadius      Trefferfläche in Pixeln
 * @param knockbackFactor 0 = lässt sich nicht wegstoßen
 * @param sight           ab dieser Entfernung greift er an
 * @param attackRange     ab dieser Entfernung holt er aus
 * @param keepDistance    näher lässt ein Fernkämpfer niemanden heran
 * @param windupTicks     sichtbare Ankündigung vor jedem Angriff
 * @param aimLockTicks    so lange vor dem Angriff steht die Richtung fest
 * @param cooldownTicks   Pause nach dem Angriff, in der er sich schon wieder bewegt
 * @param reach           Reichweite des Schlags, nur Nahkämpfer
 * @param arc             Winkel des Schlags in Grad, nur Nahkämpfer
 * @param projectile      Kennung aus projectiles.json, nur Fernkämpfer
 */
public record EnemyConfig(String id, Behavior behavior, double health, double damage, double defense,
                          float speed, float hitboxWidth, float hitboxHeight, float bodyRadius,
                          float knockbackFactor, float sight, float attackRange, float keepDistance,
                          int windupTicks, int aimLockTicks, int recoverTicks, int cooldownTicks,
                          float reach, float arc, String projectile) {
    /** Kürzer ließe sich ein Angriff bei 150 ms Ping nicht mehr rechtzeitig erkennen. */
    private static final int MIN_WINDUP_TICKS = 30;

    public enum Behavior {
        MELEE,
        RANGED
    }

    void validate() {
        GameData.requirePresent("enemies.json: id", id);
        String name = "enemies.json: " + id;
        GameData.requirePresent(name + ".behavior", behavior);
        GameData.requireInRange(name + ".health", (float) health, 1, 1e9f);
        GameData.requireInRange(name + ".damage", (float) damage, 0, 1e9f);
        GameData.requireInRange(name + ".defense", (float) defense, 0, 1e9f);
        GameData.requireInRange(name + ".speed", speed, 1, 400);
        GameData.requireInRange(name + ".hitboxWidth", hitboxWidth, 1, 16);
        GameData.requireInRange(name + ".hitboxHeight", hitboxHeight, 1, 16);
        GameData.requireInRange(name + ".bodyRadius", bodyRadius, 1, 64);
        GameData.requireInRange(name + ".knockbackFactor", knockbackFactor, 0, 10);
        GameData.requireInRange(name + ".sight", sight, 1, 2000);
        GameData.requireInRange(name + ".attackRange", attackRange, 1, 2000);
        GameData.requireInRange(name + ".keepDistance", keepDistance, 0, attackRange);
        GameData.requireInRange(name + ".windupTicks", windupTicks, MIN_WINDUP_TICKS, 600);
        GameData.requireInRange(name + ".aimLockTicks", aimLockTicks, 0, windupTicks);
        GameData.requireInRange(name + ".recoverTicks", recoverTicks, 1, 600);
        GameData.requireInRange(name + ".cooldownTicks", cooldownTicks, 0, 6000);
        if (behavior == Behavior.MELEE) {
            GameData.requireInRange(name + ".reach", reach, 1, 300);
            GameData.requireInRange(name + ".arc", arc, 1, 360);
        } else {
            GameData.requirePresent(name + ".projectile", projectile);
        }
    }
}
