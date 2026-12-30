package terra.shared.entity;

import terra.shared.core.GameConstants;
import terra.shared.data.PlayerConfig;
import terra.shared.world.Collision;
import terra.shared.world.TileMap;

/**
 * Bewegungsregel für genau einen Tick. Server und Client-Vorhersage benutzen dieselbe Klasse,
 * deshalb liefern beide aus gleichen Eingaben das gleiche Ergebnis.
 */
public final class PlayerMovement {
    private static final float DIAGONAL = 0.70710677f;

    private final TileMap map;
    private final PlayerConfig config;

    public PlayerMovement(TileMap map, PlayerConfig config) {
        this.map = map;
        this.config = config;
    }

    public PlayerState step(PlayerState state, int buttons) {
        int directionX = axis(buttons, InputButtons.RIGHT, InputButtons.LEFT);
        int directionY = axis(buttons, InputButtons.UP, InputButtons.DOWN);
        if (directionX == 0 && directionY == 0) {
            return state.moving() ? new PlayerState(state.x(), state.y(), state.facing(), false) : state;
        }
        float distance = config.speed() * GameConstants.TICK_SECONDS;
        if (directionX != 0 && directionY != 0) {
            distance *= DIAGONAL;
        }
        float width = config.hitboxWidth();
        float height = config.hitboxHeight();
        float x = Collision.moveX(map, state.x(), state.y(), width, height, directionX * distance);
        float y = Collision.moveY(map, x, state.y(), width, height, directionY * distance);
        boolean moved = x != state.x() || y != state.y();
        return new PlayerState(x, y, facing(state.facing(), directionX, directionY), moved);
    }

    private static int axis(int buttons, int positive, int negative) {
        return ((buttons & positive) != 0 ? 1 : 0) - ((buttons & negative) != 0 ? 1 : 0);
    }

    /** Diagonal bleibt die bisherige Blickrichtung, solange sie zur Bewegung passt. */
    private static Direction facing(Direction current, int directionX, int directionY) {
        Direction horizontal = directionX > 0 ? Direction.RIGHT : Direction.LEFT;
        Direction vertical = directionY > 0 ? Direction.UP : Direction.DOWN;
        if (directionX == 0) {
            return vertical;
        }
        if (directionY == 0) {
            return horizontal;
        }
        return current == vertical ? vertical : horizontal;
    }
}
