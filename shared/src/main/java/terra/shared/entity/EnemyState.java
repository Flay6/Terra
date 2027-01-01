package terra.shared.entity;

/**
 * Sichtbarer Zustand eines Gegners. x und y sind die Mitte der Füße, gerundet auf Achtelpixel.
 *
 * @param type          Stelle in enemies.json
 * @param aim           Blick- und Angriffsrichtung
 * @param actionStart   Server-Tick, in dem die Aktion begann
 * @param healthPercent 1 bis 100
 */
public record EnemyState(int type, float x, float y, int aim, EnemyAction action, int actionStart, int healthPercent)
        implements Interpolated<EnemyState> {
    @Override
    public EnemyState towards(EnemyState next, float share) {
        return new EnemyState(next.type, Interpolated.mix(x, next.x, share), Interpolated.mix(y, next.y, share),
                next.aim, next.action, next.actionStart, next.healthPercent);
    }
}
