package terra.shared.entity;

/** Bewegungszustand einer Figur. x und y sind die Mitte der Füße in Pixeln. */
public record PlayerState(float x, float y, Direction facing, boolean moving) {
    public static PlayerState standingAt(float x, float y) {
        return new PlayerState(x, y, Direction.DOWN, false);
    }
}
