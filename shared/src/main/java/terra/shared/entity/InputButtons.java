package terra.shared.entity;

/** Gedrückte Bewegungstasten eines Ticks als Bitmaske. */
public final class InputButtons {
    public static final int UP = 1;
    public static final int DOWN = 1 << 1;
    public static final int LEFT = 1 << 2;
    public static final int RIGHT = 1 << 3;
    public static final int ALL = UP | DOWN | LEFT | RIGHT;

    private InputButtons() {
    }

    public static boolean isValid(int buttons) {
        return (buttons & ~ALL) == 0;
    }
}
