package terra.server.combat;

import java.util.ArrayList;
import java.util.List;

import terra.server.entity.Enemy;
import terra.shared.core.GameConstants;
import terra.shared.core.SplitMix64;
import terra.shared.world.TileMap;

/** Lager, an dem eine Gruppe von Gegnern steht und nach einer Pause neu erscheint. */
final class Camp {
    /** Abstand zum Startpunkt in Tiles, größer als jede Sichtweite. Dort ist man sicher. */
    static final int MIN_START_DISTANCE = 17;
    private static final int MIN_DISTANCE = 11;
    private static final int ATTEMPTS = 2000;
    private static final int RADIUS = 2;

    private final int tileX;
    private final int tileY;
    private final List<Enemy> enemies = new ArrayList<>();
    /** Ab diesem Tick dürfen neue Gegner erscheinen. */
    private int nextSpawnTick;

    Camp(int tileX, int tileY) {
        this.tileX = tileX;
        this.tileY = tileY;
    }

    /** Verteilt Lager auf freie Flächen. Passen nicht alle auf die Karte, werden es weniger. */
    static List<Camp> place(TileMap map, int count, SplitMix64 random) {
        List<Camp> camps = new ArrayList<>();
        for (int i = 0; i < ATTEMPTS && camps.size() < count; i++) {
            int x = random.nextInt(map.width());
            int y = random.nextInt(map.height());
            boolean farFromOthers = camps.stream()
                    .allMatch(camp -> Math.hypot(camp.tileX - x, camp.tileY - y) >= MIN_DISTANCE);
            if (farFromOthers && Math.hypot(x - map.spawnTileX(), y - map.spawnTileY()) >= MIN_START_DISTANCE
                    && freeTiles(map, x, y).size() > RADIUS * RADIUS * 4) {
                camps.add(new Camp(x, y));
            }
        }
        return camps;
    }

    float x() {
        return center(tileX);
    }

    float y() {
        return center(tileY);
    }

    List<Enemy> enemies() {
        return enemies;
    }

    boolean isReady(int tick) {
        return enemies.isEmpty() && tick >= nextSpawnTick;
    }

    void remove(Enemy enemy, int tick, int pauseTicks) {
        enemies.remove(enemy);
        nextSpawnTick = tick + pauseTicks;
    }

    /** Verschiedene freie Stellen für neue Gegner. */
    List<float[]> spawnPoints(TileMap map, int count, SplitMix64 random) {
        List<int[]> free = freeTiles(map, tileX, tileY);
        List<float[]> points = new ArrayList<>();
        while (points.size() < count && !free.isEmpty()) {
            int[] tile = free.remove(random.nextInt(free.size()));
            points.add(new float[] {center(tile[0]), center(tile[1])});
        }
        return points;
    }

    private static List<int[]> freeTiles(TileMap map, int centerX, int centerY) {
        List<int[]> free = new ArrayList<>();
        for (int y = centerY - RADIUS; y <= centerY + RADIUS; y++) {
            for (int x = centerX - RADIUS; x <= centerX + RADIUS; x++) {
                if (!map.isSolid(x, y)) {
                    free.add(new int[] {x, y});
                }
            }
        }
        return free;
    }

    private static float center(int tile) {
        return (tile + 0.5f) * GameConstants.TILE_SIZE;
    }
}
