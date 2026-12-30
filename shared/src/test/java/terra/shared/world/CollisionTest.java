package terra.shared.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

class CollisionTest {
    private static final float WIDTH = 10;
    private static final float HEIGHT = 6;

    /** 9x9 Tiles frei, nur Tile (4,4) mit den Pixeln 64 bis 80 ist fest. */
    private static TileMap mapWithRock() {
        TileType[] tiles = new TileType[81];
        Arrays.fill(tiles, TileType.GRASS);
        tiles[4 * 9 + 4] = TileType.ROCK;
        return new TileMap(9, 9, tiles, 0, 0);
    }

    @Test
    void stopsExactlyAtEverySide() {
        TileMap map = mapWithRock();
        assertEquals(59, Collision.moveX(map, 50, 72, WIDTH, HEIGHT, 20));
        assertEquals(85, Collision.moveX(map, 95, 72, WIDTH, HEIGHT, -20));
        assertEquals(61, Collision.moveY(map, 72, 50, WIDTH, HEIGHT, 20));
        assertEquals(83, Collision.moveY(map, 72, 95, WIDTH, HEIGHT, -20));
    }

    @Test
    void touchingWallDoesNotBlockSlidingOrLeaving() {
        TileMap map = mapWithRock();
        assertEquals(59, Collision.moveX(map, 59, 72, WIDTH, HEIGHT, 1));
        assertEquals(73, Collision.moveY(map, 59, 72, WIDTH, HEIGHT, 1));
        assertEquals(58, Collision.moveX(map, 59, 72, WIDTH, HEIGHT, -1));
    }

    @Test
    void fastMovementCannotSkipWalls() {
        TileMap map = mapWithRock();
        assertEquals(59, Collision.moveX(map, 20, 72, WIDTH, HEIGHT, 110));
        assertEquals(139, Collision.moveX(map, 100, 20, WIDTH, HEIGHT, 10_000));
        assertEquals(3, Collision.moveY(map, 20, 100, WIDTH, HEIGHT, -10_000));
    }

    @Test
    void isFreeChecksWholeBox() {
        TileMap map = mapWithRock();
        assertTrue(Collision.isFree(map, 59, 72, WIDTH, HEIGHT));
        assertFalse(Collision.isFree(map, 60, 72, WIDTH, HEIGHT));
        assertFalse(Collision.isFree(map, 4, 72, WIDTH, HEIGHT));
    }
}
