package terra.shared.data;

/**
 * Ein Angriff einer Waffe. Ohne {@code projectile} trifft er alles im Kreisausschnitt vor der Figur.
 *
 * @param windupTicks Ticks vom Start bis zum Treffer oder Schuss
 * @param ticks       gesamte Dauer
 * @param damage      Faktor auf den Angriffswert der Figur
 * @param knockback   Anfangstempo des Rückstoßes in Pixeln pro Sekunde
 * @param interrupts  bricht auch einen schon angekündigten Angriff des Gegners ab
 * @param moveFactor  Anteil des normalen Lauftempos während des Angriffs
 * @param lunge       Schritt nach vorn während des Ausholens in Pixeln pro Sekunde
 * @param range       Reichweite im Nahkampf in Pixeln
 * @param arc         Winkel im Nahkampf in Grad
 * @param projectile  Kennung aus projectiles.json oder {@code null} im Nahkampf
 */
public record AttackConfig(int windupTicks, int ticks, float damage, float knockback, boolean interrupts,
                           float staminaCost, float manaCost, float moveFactor, float lunge,
                           float range, float arc, String projectile) {
    public boolean isMelee() {
        return projectile == null;
    }

    void validate(String name, PlayerConfig player) {
        GameData.requireInRange(name + ".windupTicks", windupTicks, 1, 250);
        GameData.requireInRange(name + ".ticks", ticks, windupTicks + 1, 255);
        GameData.requireInRange(name + ".damage", damage, 0, 1000);
        GameData.requireInRange(name + ".knockback", knockback, 0, 1000);
        GameData.requireInRange(name + ".staminaCost", staminaCost, 0, player.stamina());
        GameData.requireInRange(name + ".manaCost", manaCost, 0, player.mana());
        GameData.requireInRange(name + ".moveFactor", moveFactor, 0, 1);
        GameData.requireInRange(name + ".lunge", lunge, 0, 1000);
        if (isMelee()) {
            GameData.requireInRange(name + ".range", range, 1, 300);
            GameData.requireInRange(name + ".arc", arc, 1, 360);
        }
    }
}
