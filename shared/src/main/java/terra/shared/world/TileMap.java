package terra.shared.world;

import java.nio.ByteBuffer;
import java.util.Objects;
import java.util.zip.CRC32;

import terra.shared.core.GameConstants;

/**
 * Karte. Zeile 0 liegt unten, y wächst nach oben. Im Dungeon ändern sich einzelne Tiles, zum Beispiel
 * Tore, darum haben Server und Client immer eigene Exemplare.
 */
public final class TileMap {
    private final int width;
    private final int height;
    private final int spawnTileX;
    private final int spawnTileY;
    private final byte[] tiles;

    public TileMap(int width, int height, TileType[] tiles, int spawnTileX, int spawnTileY) {
        if (width <= 0 || height <= 0 || tiles.length != width * height) {
            throw new IllegalArgumentException("Kartengröße passt nicht zu den Tiles");
        }
        this.width = width;
        this.height = height;
        this.spawnTileX = spawnTileX;
        this.spawnTileY = spawnTileY;
        this.tiles = new byte[tiles.length];
        for (int i = 0; i < tiles.length; i++) {
            this.tiles[i] = Objects.requireNonNull(tiles[i]).id();
        }
        if (isSolid(spawnTileX, spawnTileY)) {
            throw new IllegalArgumentException("Startpunkt ist blockiert");
        }
    }

    private TileMap(TileMap other) {
        width = other.width;
        height = other.height;
        spawnTileX = other.spawnTileX;
        spawnTileY = other.spawnTileY;
        tiles = other.tiles.clone();
    }

    public TileMap copy() {
        return new TileMap(this);
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public int pixelWidth() {
        return width * GameConstants.TILE_SIZE;
    }

    public int pixelHeight() {
        return height * GameConstants.TILE_SIZE;
    }

    public int spawnTileX() {
        return spawnTileX;
    }

    public int spawnTileY() {
        return spawnTileY;
    }

    public float spawnX() {
        return (spawnTileX + 0.5f) * GameConstants.TILE_SIZE;
    }

    public float spawnY() {
        return (spawnTileY + 0.5f) * GameConstants.TILE_SIZE;
    }

    public boolean contains(int tileX, int tileY) {
        return tileX >= 0 && tileY >= 0 && tileX < width && tileY < height;
    }

    public TileType get(int tileX, int tileY) {
        if (!contains(tileX, tileY)) {
            throw new IndexOutOfBoundsException("Tile " + tileX + "," + tileY);
        }
        return TileType.byId(tiles[tileY * width + tileX]);
    }

    public void set(int tileX, int tileY, TileType type) {
        if (!contains(tileX, tileY)) {
            throw new IndexOutOfBoundsException("Tile " + tileX + "," + tileY);
        }
        tiles[tileY * width + tileX] = type.id();
    }

    /** Tile an einer Stelle in Pixeln, außerhalb der Karte {@code null}. */
    public TileType at(float x, float y) {
        int tileX = (int) Math.floor(x / GameConstants.TILE_SIZE);
        int tileY = (int) Math.floor(y / GameConstants.TILE_SIZE);
        return contains(tileX, tileY) ? get(tileX, tileY) : null;
    }

    /** Alles außerhalb der Karte ist fest. */
    public boolean isSolid(int tileX, int tileY) {
        return !contains(tileX, tileY) || get(tileX, tileY).solid();
    }

    /** Hält diese Stelle in Pixeln ein Geschoss auf? */
    public boolean blocksShotAt(float x, float y) {
        TileType type = at(x, y);
        return type == null || type.blocksShots();
    }

    /** Vergleichswert, mit dem der Client prüft, ob er dieselbe Karte erzeugt hat wie der Server. */
    public int checksum() {
        CRC32 crc = new CRC32();
        crc.update(ByteBuffer.allocate(16)
                .putInt(width).putInt(height).putInt(spawnTileX).putInt(spawnTileY).flip());
        crc.update(tiles);
        return (int) crc.getValue();
    }
}
