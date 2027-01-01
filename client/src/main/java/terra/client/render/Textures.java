package terra.client.render;

import java.nio.ByteBuffer;
import java.util.stream.IntStream;

import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;

/** Technische Texturen, die keine Zeichnung sind und darum nicht als Datei vorliegen. */
final class Textures {
    private static final int NOISE_SIZE = 256;
    private static final int GLOW_SIZE = 128;

    private Textures() {
    }

    /** Nahtloses Rauschen. Rot: weiche Wolken, Grün: breite Bänder, Blau: feine Flecken. */
    static Texture noise() {
        ValueNoise clouds = new ValueNoise(1, 5);
        ValueNoise bands = new ValueNoise(2, 7);
        ValueNoise spots = new ValueNoise(3, 24);
        byte[] bytes = new byte[NOISE_SIZE * NOISE_SIZE * 4];
        IntStream.range(0, NOISE_SIZE * NOISE_SIZE).parallel().forEach(i -> {
            float x = (float) (i % NOISE_SIZE) / NOISE_SIZE;
            float y = (float) (i / NOISE_SIZE) / NOISE_SIZE;
            bytes[i * 4] = (byte) (clouds.layered(x * 5, y * 5, 4) * 255);
            bytes[i * 4 + 1] = (byte) (bands.layered(x * 7, y * 7, 3) * 255);
            bytes[i * 4 + 2] = (byte) (spots.layered(x * 24, y * 24, 2) * 255);
            bytes[i * 4 + 3] = (byte) 255;
        });
        Texture texture = texture(NOISE_SIZE, bytes);
        texture.setWrap(Texture.TextureWrap.Repeat, Texture.TextureWrap.Repeat);
        return texture;
    }

    /** Runder, nach außen weich auslaufender Lichtfleck. */
    static Texture glow() {
        byte[] bytes = new byte[GLOW_SIZE * GLOW_SIZE * 4];
        for (int i = 0; i < GLOW_SIZE * GLOW_SIZE; i++) {
            double x = (i % GLOW_SIZE + 0.5) / GLOW_SIZE * 2 - 1;
            double y = (i / GLOW_SIZE + 0.5) / GLOW_SIZE * 2 - 1;
            double rest = Math.max(0, 1 - Math.hypot(x, y));
            byte value = (byte) (rest * rest * (1.6 - 0.6 * rest) * 255);
            bytes[i * 4] = value;
            bytes[i * 4 + 1] = value;
            bytes[i * 4 + 2] = value;
            bytes[i * 4 + 3] = (byte) 255;
        }
        return texture(GLOW_SIZE, bytes);
    }

    /** Ein weißer Punkt für Partikel. */
    static Texture dot() {
        return texture(1, new byte[] {-1, -1, -1, -1});
    }

    private static Texture texture(int size, byte[] bytes) {
        Pixmap pixmap = new Pixmap(size, size, Pixmap.Format.RGBA8888);
        ByteBuffer pixels = pixmap.getPixels();
        pixels.put(bytes);
        pixels.flip();
        Texture texture = new Texture(pixmap);
        texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        pixmap.dispose();
        return texture;
    }
}
