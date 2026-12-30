package terra.shared.world;

import java.util.Arrays;

import terra.shared.core.SplitMix64;

/**
 * Erzeugt die Testlandschaft für Bewegung und Kollision aus einem Seed. Rechnet nur mit
 * Ganzzahlen, damit Server und Client überall dieselbe Karte erhalten.
 */
public final class TestMapGenerator {
    public static final int WIDTH = 96;
    public static final int HEIGHT = 64;

    private static final int BORDER = 2;
    private static final int SPAWN_CLEARING = 4;
    private static final int TREE_SPACING = 2;
    private static final int PONDS = 4;
    private static final int TREE_ATTEMPTS = 320;
    private static final int BUSH_ATTEMPTS = 110;
    private static final int ROCK_ATTEMPTS = 80;

    private static final long STREAM_PATHS = 1;
    private static final long STREAM_WATER = 2;
    private static final long STREAM_OBJECTS = 3;

    private final long seed;
    private final TileType[] tiles = new TileType[WIDTH * HEIGHT];
    private final int spawnX = WIDTH / 2;
    private final int spawnY = HEIGHT / 2;

    private TestMapGenerator(long seed) {
        this.seed = seed;
    }

    public static TileMap generate(long seed) {
        return new TestMapGenerator(seed).build();
    }

    private TileMap build() {
        Arrays.fill(tiles, TileType.GRASS);
        carvePaths();
        placePonds();
        SplitMix64 random = SplitMix64.stream(seed, STREAM_OBJECTS);
        scatter(random, TileType.TREE, TREE_ATTEMPTS);
        scatter(random, TileType.BUSH, BUSH_ATTEMPTS);
        scatter(random, TileType.ROCK, ROCK_ATTEMPTS);
        placeBorder();
        fillUnreachable();
        return new TileMap(WIDTH, HEIGHT, tiles, spawnX, spawnY);
    }

    /** Zwei gewundene, zwei Tiles breite Wege, die sich am Startpunkt kreuzen. */
    private void carvePaths() {
        SplitMix64 random = SplitMix64.stream(seed, STREAM_PATHS);
        carveHorizontal(random, 1);
        carveHorizontal(random, -1);
        carveVertical(random, 1);
        carveVertical(random, -1);
    }

    private void carveHorizontal(SplitMix64 random, int step) {
        int y = spawnY;
        for (int x = spawnX; x >= 0 && x < WIDTH; x += step) {
            carve(x, y);
            if (random.nextInt(4) == 0) {
                y = Math.clamp(y + random.nextInt(-1, 1), BORDER + 2, HEIGHT - BORDER - 4);
                carve(x, y);
            }
        }
    }

    private void carveVertical(SplitMix64 random, int step) {
        int x = spawnX;
        for (int y = spawnY; y >= 0 && y < HEIGHT; y += step) {
            carve(x, y);
            if (random.nextInt(4) == 0) {
                x = Math.clamp(x + random.nextInt(-1, 1), BORDER + 2, WIDTH - BORDER - 4);
                carve(x, y);
            }
        }
    }

    private void carve(int x, int y) {
        for (int dy = 0; dy < 2; dy++) {
            for (int dx = 0; dx < 2; dx++) {
                if (inside(x + dx, y + dy)) {
                    tiles[index(x + dx, y + dy)] = TileType.PATH;
                }
            }
        }
    }

    private void placePonds() {
        SplitMix64 random = SplitMix64.stream(seed, STREAM_WATER);
        for (int i = 0; i < PONDS; i++) {
            int centerX = random.nextInt(10, WIDTH - 11);
            int centerY = random.nextInt(8, HEIGHT - 9);
            for (int blob = 0; blob < 4; blob++) {
                fillPond(centerX + random.nextInt(-3, 3), centerY + random.nextInt(-2, 2), random.nextInt(2, 4));
            }
        }
    }

    private void fillPond(int centerX, int centerY, int radius) {
        for (int y = centerY - radius; y <= centerY + radius; y++) {
            for (int x = centerX - radius; x <= centerX + radius; x++) {
                int dx = x - centerX;
                int dy = y - centerY;
                if (dx * dx + dy * dy <= radius * radius + 1 && isOpenGrass(x, y)) {
                    tiles[index(x, y)] = TileType.WATER;
                }
            }
        }
    }

    private void scatter(SplitMix64 random, TileType type, int attempts) {
        for (int i = 0; i < attempts; i++) {
            int x = random.nextInt(WIDTH);
            int y = random.nextInt(HEIGHT);
            if (isOpenGrass(x, y) && (type != TileType.TREE || !treeNear(x, y))) {
                tiles[index(x, y)] = type;
            }
        }
    }

    private boolean isOpenGrass(int x, int y) {
        boolean inClearing = Math.abs(x - spawnX) <= SPAWN_CLEARING && Math.abs(y - spawnY) <= SPAWN_CLEARING;
        return inside(x, y) && !inClearing && tiles[index(x, y)] == TileType.GRASS;
    }

    private boolean treeNear(int x, int y) {
        for (int ny = y - TREE_SPACING; ny <= y + TREE_SPACING; ny++) {
            for (int nx = x - TREE_SPACING; nx <= x + TREE_SPACING; nx++) {
                if (inside(nx, ny) && tiles[index(nx, ny)] == TileType.TREE) {
                    return true;
                }
            }
        }
        return false;
    }

    private void placeBorder() {
        for (int y = 0; y < HEIGHT; y++) {
            for (int x = 0; x < WIDTH; x++) {
                if (x < BORDER || y < BORDER || x >= WIDTH - BORDER || y >= HEIGHT - BORDER) {
                    tiles[index(x, y)] = (x + y * 2) % 5 == 0 ? TileType.TREE : TileType.BUSH;
                }
            }
        }
    }

    /** Eingeschlossene Lücken werden zugewachsen, damit jedes freie Tile erreichbar ist. */
    private void fillUnreachable() {
        boolean[] reached = Reachability.from(spawnX, spawnY, WIDTH, HEIGHT, i -> tiles[i].solid());
        for (int i = 0; i < tiles.length; i++) {
            if (!reached[i] && !tiles[i].solid()) {
                tiles[i] = TileType.BUSH;
            }
        }
    }

    private static boolean inside(int x, int y) {
        return x >= 0 && y >= 0 && x < WIDTH && y < HEIGHT;
    }

    private static int index(int x, int y) {
        return y * WIDTH + x;
    }
}
