package terra.shared.entity;

/** Gedrückte Tasten eines Ticks als Bitmaske. */
public final class InputButtons {
    public static final int UP = 1;
    public static final int DOWN = 1 << 1;
    public static final int LEFT = 1 << 2;
    public static final int RIGHT = 1 << 3;
    public static final int ATTACK = 1 << 4;
    public static final int SPECIAL = 1 << 5;
    public static final int DODGE = 1 << 6;
    public static final int INTERACT = 1 << 7;
    public static final int MOVEMENT = UP | DOWN | LEFT | RIGHT;
    public static final int ALL = MOVEMENT | ATTACK | SPECIAL | DODGE | INTERACT;

    private InputButtons() {
    }

    public static boolean isValid(int buttons) {
        return (buttons & ~ALL) == 0;
    }
}
