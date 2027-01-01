package terra.shared.entity;

/**
 * Eingabe eines Ticks.
 *
 * @param buttons  Bitmaske aus {@link InputButtons}
 * @param aim      Zielrichtung, siehe {@link terra.shared.core.Angles}
 * @param weapon   Nummer der gewünschten Waffe
 * @param viewTick Server-Tick, den der Spieler bei Gegnern gerade gesehen hat
 */
public record PlayerInput(int buttons, int aim, int weapon, int viewTick) {
    public static final PlayerInput NONE = keys(0);

    /** Nur Tasten, Zielrichtung nach rechts und erste Waffe. */
    public static PlayerInput keys(int buttons) {
        return new PlayerInput(buttons, 0, 0, 0);
    }

    public boolean has(int button) {
        return (buttons & button) != 0;
    }

    public PlayerInput seenAt(int tick) {
        return new PlayerInput(buttons, aim, weapon, tick);
    }
}
