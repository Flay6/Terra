package terra.shared.world;

import java.util.Arrays;

import terra.shared.base.BuildingType;
import terra.shared.core.SplitMix64;

/**
 * Erzeugt die Heimatbasis aus einem Seed: in der Mitte das Dorf mit festen Bauplätzen, ringsum Wildnis.
 * Rechnet nur mit Ganzzahlen, damit Server und Client überall dieselbe Karte erhalten.
 */
public final class BaseMapGenerator {
    public static final int WIDTH = 96;
    public static final int HEIGHT = 64;

    private static final int BORDER = 2;
    private static final int SPAWN_CLEARING = 4;
    /** So weit reicht das Dorf vom Startpunkt nach links und rechts, unten und oben. */
    private static final int VILLAGE_SIDE = 15;
    private static final int VILLAGE_DOWN = 15;
    private static final int VILLAGE_UP = 9;
    /** Vor den Häusern bleiben Bäume weiter weg, sonst verdecken ihre Kronen den Eingang. */
    private static final int TREE_DISTANCE = 3;
    private static final int TREE_SPACING = 3;
    /** Kantenlänge der Flächen, zwischen deren Baumdichten gemischt wird. Ergibt Haine und Lichtungen. */
    private static final int GROVE_SIZE = 12;
    private static final int TORCH_SPACING = 9;
    private static final int PONDS = 4;
    private static final int TREE_ATTEMPTS = 1500;
    private static final int BUSH_ATTEMPTS = 110;
    private static final int ROCK_ATTEMPTS = 80;

    private static final long STREAM_PATHS = 1;
    private static final long STREAM_WATER = 2;
    private static final long STREAM_OBJECTS = 3;
    private static final long STREAM_GROVES = 4;

    private final long seed;
    private final TileType[] tiles = new TileType[WIDTH * HEIGHT];
    private final int spawnX = WIDTH / 2;
    private final int spawnY = HEIGHT / 2;

    private BaseMapGenerator(long seed) {
        this.seed = seed;
    }

    public static TileMap generate(long seed) {
        return new BaseMapGenerator(seed).build();
    }

    private TileMap build() {
        Arrays.fill(tiles, TileType.GRASS);
        carvePaths();
        placePonds();
        placeBuildings();
        SplitMix64 random = SplitMix64.stream(seed, STREAM_OBJECTS);
        placeTorches();
        plantTrees(random);
        scatter(random, TileType.BUSH, BUSH_ATTEMPTS);
        scatter(random, TileType.ROCK, ROCK_ATTEMPTS);
        placeBorder();
        fillUnreachable();
        return new TileMap(WIDTH, HEIGHT, tiles, spawnX, spawnY);
    }

    /** Zwei zwei Tiles breite Wege, die sich am Startpunkt kreuzen. Außerhalb des Dorfs winden sie sich. */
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
            if (random.nextInt(4) == 0 && !inVillage(x, y, 1)) {
                y = Math.clamp(y + random.nextInt(-1, 1), BORDER + 2, HEIGHT - BORDER - 4);
                carve(x, y);
            }
        }
    }

    private void carveVertical(SplitMix64 random, int step) {
        int x = spawnX;
        for (int y = spawnY; y >= 0 && y < HEIGHT; y += step) {
            carve(x, y);
            if (random.nextInt(4) == 0 && !inVillage(x, y, 1)) {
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

    /** Setzt die Gebäude und führt von jedem Eingang einen Weg zur nächsten Straße. */
    private void placeBuildings() {
        for (BuildingType type : BuildingType.values()) {
            int left = spawnX + type.left();
            int bottom = spawnY + type.bottom();
            for (int y = bottom; y < bottom + type.height(); y++) {
                for (int x = left; x < left + type.width(); x++) {
                    tiles[index(x, y)] = type == BuildingType.PORTAL ? TileType.PORTAL : TileType.BUILDING;
                }
            }
            if (type == BuildingType.PORTAL) {
                continue;
            }
            int door = left + type.width() / 2;
            if (type.bottom() > 0) {
                carve(door, bottom - 2);
            } else {
                for (int x = Math.min(door, spawnX); x <= Math.max(door, spawnX); x++) {
                    carve(x, bottom - 2);
                }
            }
            tiles[index(left - 1, bottom)] = TileType.TORCH;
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
                if (dx * dx + dy * dy <= radius * radius + 1 && isOpenGrass(x, y) && !inVillage(x, y, 0)) {
                    tiles[index(x, y)] = TileType.WATER;
                }
            }
        }
    }

    private void scatter(SplitMix64 random, TileType type, int attempts) {
        for (int i = 0; i < attempts; i++) {
            int x = random.nextInt(WIDTH);
            int y = random.nextInt(HEIGHT);
            if (isOpenGrass(x, y) && !nearBuilding(x, y)) {
                tiles[index(x, y)] = type;
            }
        }
    }

    /** Fackeln stehen in festem Abstand am Rand der waagerechten Wege und an den Ecken der Startlichtung. */
    private void placeTorches() {
        for (int x = BORDER + 2; x < WIDTH - BORDER - 2; x += TORCH_SPACING) {
            for (int y = HEIGHT - BORDER - 2; y > BORDER; y--) {
                if (isOpenGrass(x, y) && !inVillage(x, y, 0) && tiles[index(x, y - 1)] == TileType.PATH) {
                    tiles[index(x, y)] = TileType.TORCH;
                    break;
                }
            }
        }
        for (int dx = -SPAWN_CLEARING; dx <= SPAWN_CLEARING; dx += 2 * SPAWN_CLEARING) {
            for (int dy = -SPAWN_CLEARING; dy <= SPAWN_CLEARING; dy += 2 * SPAWN_CLEARING) {
                if (tiles[index(spawnX + dx, spawnY + dy)] == TileType.GRASS) {
                    tiles[index(spawnX + dx, spawnY + dy)] = TileType.TORCH;
                }
            }
        }
    }

    private void plantTrees(SplitMix64 random) {
        for (int i = 0; i < TREE_ATTEMPTS; i++) {
            int x = random.nextInt(WIDTH);
            int y = random.nextInt(HEIGHT);
            if (random.nextInt(100) < treeDensity(x, y) && isOpenGrass(x, y) && !inVillage(x, y, TREE_DISTANCE)
                    && !treeNear(x, y)) {
                tiles[index(x, y)] = TileType.TREE;
            }
        }
    }

    /** Prozent von 0 bis 100, weich gemischt zwischen den Ecken der Flächen. Nur Ganzzahlen. */
    private int treeDensity(int x, int y) {
        int cellX = x / GROVE_SIZE;
        int cellY = y / GROVE_SIZE;
        int right = x % GROVE_SIZE;
        int up = y % GROVE_SIZE;
        int bottom = grove(cellX, cellY) * (GROVE_SIZE - right) + grove(cellX + 1, cellY) * right;
        int top = grove(cellX, cellY + 1) * (GROVE_SIZE - right) + grove(cellX + 1, cellY + 1) * right;
        int density = (bottom * (GROVE_SIZE - up) + top * up) / (GROVE_SIZE * GROVE_SIZE);
        return Math.max(0, density * 2 - 75);
    }

    private int grove(int cellX, int cellY) {
        return SplitMix64.stream(seed, STREAM_GROVES + ((long) cellY * WIDTH + cellX) * 16).nextInt(101);
    }

    private boolean isOpenGrass(int x, int y) {
        boolean inClearing = Math.abs(x - spawnX) <= SPAWN_CLEARING && Math.abs(y - spawnY) <= SPAWN_CLEARING;
        return inside(x, y) && !inClearing && tiles[index(x, y)] == TileType.GRASS;
    }

    private boolean inVillage(int x, int y, int margin) {
        return Math.abs(x - spawnX) <= VILLAGE_SIDE + margin && y >= spawnY - VILLAGE_DOWN - margin
                && y <= spawnY + VILLAGE_UP + margin;
    }

    /** Rund um die Häuser und vor allem vor ihren Eingängen bleibt Platz. */
    private boolean nearBuilding(int x, int y) {
        for (BuildingType type : BuildingType.values()) {
            int dx = x - spawnX - type.left();
            int dy = y - spawnY - type.bottom();
            if (dx >= -2 && dx < type.width() + 2 && dy >= -4 && dy < type.height() + 1) {
                return true;
            }
        }
        return false;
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
                    tiles[index(x, y)] = (x + y * 2) % 7 == 0 ? TileType.TREE : TileType.BUSH;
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
