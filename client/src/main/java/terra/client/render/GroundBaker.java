package terra.client.render;

import java.nio.ByteOrder;
import java.util.stream.IntStream;

import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;

import terra.shared.world.TileMap;

/**
 * Rechnet den Boden der ganzen Karte einmal beim Laden in ein Bild, ohne sichtbare Kacheln.
 * Deckung 1 ist Land, darunter Wasser: Je höher der Wert, desto tiefer. Zeile 0 liegt unten.
 */
final class GroundBaker {
    private static final int TEXTURE_SIZE = 256;
    private static final int WATER_MAX_ALPHA = 150;

    private final Terrain terrain;
    private final int width;
    private final int height;
    private final int[] grass = pixels(SpriteSheet.GROUND_GRASS);
    private final int[] meadow = pixels(SpriteSheet.GROUND_MEADOW);
    private final int[] forest = pixels(SpriteSheet.GROUND_FOREST);
    private final int[] earth = pixels(SpriteSheet.GROUND_EARTH);
    private final int[] shore = pixels(SpriteSheet.GROUND_SHORE);
    private final int[] water = pixels(SpriteSheet.GROUND_WATER);
    private final ValueNoise ragged;
    private final ValueNoise patches;

    private GroundBaker(TileMap map, Terrain terrain, long seed) {
        this.terrain = terrain;
        this.width = map.pixelWidth();
        this.height = map.pixelHeight();
        this.ragged = new ValueNoise(seed + 201, 0);
        this.patches = new ValueNoise(seed + 202, 0);
    }

    static Texture bake(TileMap map, Terrain terrain, long seed) {
        GroundBaker baker = new GroundBaker(map, terrain, seed);
        int[] colors = new int[baker.width * baker.height];
        IntStream.range(0, baker.height).parallel().forEach(y -> {
            for (int x = 0; x < baker.width; x++) {
                colors[y * baker.width + x] = baker.color(x, y);
            }
        });
        Pixmap pixmap = new Pixmap(baker.width, baker.height, Pixmap.Format.RGBA8888);
        pixmap.getPixels().order(ByteOrder.BIG_ENDIAN).asIntBuffer().put(colors);
        Texture texture = new Texture(pixmap);
        texture.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        pixmap.dispose();
        return texture;
    }

    private int color(int x, int y) {
        float edge = ragged.layered(x / 5f, y / 5f, 2) - 0.5f;
        float wet = terrain.water(x, y);
        if (wet > 0.5f) {
            int depth = Math.min(WATER_MAX_ALPHA, (int) ((wet - 0.5f) * 2 * WATER_MAX_ALPHA));
            return at(water, x, y) & 0xffffff00 | depth;
        }
        float brightness = 0.9f + 0.2f * patches.layered(x / 90f, y / 70f, 2);
        if (wet + edge * 0.1f > 0.37f) {
            return shade(at(shore, x, y), wet > 0.46f ? 0.72f : brightness);
        }
        float trodden = terrain.path(x, y) + edge * 0.34f - Math.max(0, patches.at(x / 23f, y / 23f) - 0.66f) * 1.6f;
        if (trodden > 0.5f) {
            return shade(at(earth, x, y), trodden < 0.56f ? 0.78f : brightness);
        }
        if (trodden > 0.44f) {
            brightness *= 0.9f;
        }
        if (terrain.forest(x, y) + edge * 0.5f > 0.62f) {
            return shade(at(forest, x, y), brightness);
        }
        boolean dry = terrain.meadow(x, y) + edge * 0.22f > 0.5f;
        return shade(at(dry ? meadow : grass, x, y), brightness);
    }

    private static int at(int[] image, int x, int y) {
        return image[(y % TEXTURE_SIZE) * TEXTURE_SIZE + x % TEXTURE_SIZE];
    }

    private static int shade(int rgba, float factor) {
        int red = Math.min(255, (int) ((rgba >>> 24) * factor));
        int green = Math.min(255, (int) ((rgba >>> 16 & 255) * factor));
        int blue = Math.min(255, (int) ((rgba >>> 8 & 255) * factor));
        return red << 24 | green << 16 | blue << 8 | 255;
    }

    private static int[] pixels(SpriteSheet sheet) {
        Pixmap pixmap = SpriteAtlas.load(sheet);
        int[] result = new int[TEXTURE_SIZE * TEXTURE_SIZE];
        for (int i = 0; i < result.length; i++) {
            // Das Bild steht oben links, die Karte unten links: Zeilen umdrehen.
            result[i] = pixmap.getPixel(i % TEXTURE_SIZE, TEXTURE_SIZE - 1 - i / TEXTURE_SIZE);
        }
        pixmap.dispose();
        return result;
    }
}
