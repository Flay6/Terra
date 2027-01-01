package terra.shared.data;

/**
 * Werte aus {@code data/player.json}.
 *
 * @param speed        Pixel pro Sekunde
 * @param hitboxWidth  Breite der Kollisionsfläche an den Füßen in Pixeln
 * @param hitboxHeight Höhe der Kollisionsfläche an den Füßen in Pixeln
 * @param bodyRadius   Trefferfläche für Angriffe in Pixeln
 * @param attack       Grundschaden, wird mit dem Faktor des Angriffs malgenommen
 * @param critChance   0 bis 1
 */
public record PlayerConfig(float speed, float hitboxWidth, float hitboxHeight, float bodyRadius,
                           float health, float stamina, float mana, float staminaPerSecond, float manaPerSecond,
                           float attack, float defense, float critChance, float critFactor,
                           Dodge dodge, Recovery recovery) {
    /** Ausweichrolle. Der Schutz gilt ab dem ersten Tick für {@code protectedTicks}. */
    public record Dodge(int ticks, int protectedTicks, float speed, float staminaCost) {
    }

    /**
     * Heilung, Kampfunfähigkeit und Wiederbelebung.
     *
     * @param healDelaySeconds so lange ohne Treffer, bis Leben von selbst zurückkommt
     * @param reviveHealth     Anteil des Lebens nach der Wiederbelebung
     * @param defeatSeconds    Wartezeit, wenn die ganze Gruppe am Boden liegt
     */
    public record Recovery(float healDelaySeconds, float healPerSecond, float hurtProtectionSeconds,
                           float downSeconds, float reviveSeconds, float reviveRange, float reviveHealth,
                           float defeatSeconds) {
    }

    void validate() {
        range("speed", speed, 1, 1000);
        // Breiter als ein Tile würde die Figur nicht mehr durch jede erreichbare Lücke passen.
        range("hitboxWidth", hitboxWidth, 1, 16);
        range("hitboxHeight", hitboxHeight, 1, 16);
        range("bodyRadius", bodyRadius, 1, 32);
        range("health", health, 1, 1e9f);
        range("stamina", stamina, 1, 1e6f);
        range("mana", mana, 1, 1e6f);
        range("staminaPerSecond", staminaPerSecond, 0, 1e6f);
        range("manaPerSecond", manaPerSecond, 0, 1e6f);
        range("attack", attack, 0, 1e9f);
        range("defense", defense, 0, 1e9f);
        range("critChance", critChance, 0, 1);
        range("critFactor", critFactor, 1, 100);
        GameData.requirePresent("player.json: dodge", dodge);
        range("dodge.ticks", dodge.ticks(), 1, 120);
        range("dodge.protectedTicks", dodge.protectedTicks(), 0, dodge.ticks());
        range("dodge.speed", dodge.speed(), 1, 1000);
        range("dodge.staminaCost", dodge.staminaCost(), 0, stamina);
        GameData.requirePresent("player.json: recovery", recovery);
        range("recovery.healDelaySeconds", recovery.healDelaySeconds(), 0, 600);
        range("recovery.healPerSecond", recovery.healPerSecond(), 0, 1e9f);
        range("recovery.hurtProtectionSeconds", recovery.hurtProtectionSeconds(), 0, 10);
        range("recovery.downSeconds", recovery.downSeconds(), 1, 500);
        range("recovery.reviveSeconds", recovery.reviveSeconds(), 0.1f, 60);
        range("recovery.reviveRange", recovery.reviveRange(), 1, 500);
        range("recovery.reviveHealth", recovery.reviveHealth(), 0.01f, 1);
        range("recovery.defeatSeconds", recovery.defeatSeconds(), 0, 60);
    }

    private static void range(String name, float value, float min, float max) {
        GameData.requireInRange("player.json: " + name, value, min, max);
    }
}
