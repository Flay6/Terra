package terra.client.art;

import java.awt.image.BufferedImage;

/** Bild mit ganzen Pixeln, y wächst nach unten. Zeichnen außerhalb des Randes hat keine Wirkung. */
final class Canvas {
    final int width;
    final int height;
    private final int[] pixels;

    Canvas(int width, int height) {
        this.width = width;
        this.height = height;
        this.pixels = new int[width * height];
    }

    boolean filled(int x, int y) {
        return get(x, y) != 0;
    }

    /** Farbe als 0xRRGGBB mit voller Deckung, 0 für leer. */
    int get(int x, int y) {
        return inside(x, y) ? pixels[y * width + x] : 0;
    }

    void set(int x, int y, int rgb) {
        if (inside(x, y)) {
            pixels[y * width + x] = 0xff000000 | rgb;
        }
    }

    void fill(int x, int y, int fillWidth, int fillHeight, int rgb) {
        for (int py = y; py < y + fillHeight; py++) {
            for (int px = x; px < x + fillWidth; px++) {
                set(px, py, rgb);
            }
        }
    }

    void clear(int x, int y) {
        if (inside(x, y)) {
            pixels[y * width + x] = 0;
        }
    }

    /** Setzt die gefüllten Pixel eines anderen Bildes an diese Stelle. */
    void draw(Canvas other, int left, int top) {
        for (int y = 0; y < other.height; y++) {
            for (int x = 0; x < other.width; x++) {
                if (other.filled(x, y)) {
                    set(left + x, top + y, other.get(x, y));
                }
            }
        }
    }

    /** Zieht außen um alles Gezeichnete eine ein Pixel breite Kontur. */
    void outline(int rgb) {
        boolean[] edge = new boolean[pixels.length];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                edge[y * width + x] = !filled(x, y)
                        && (filled(x - 1, y) || filled(x + 1, y) || filled(x, y - 1) || filled(x, y + 1));
            }
        }
        for (int i = 0; i < edge.length; i++) {
            if (edge[i]) {
                pixels[i] = 0xff000000 | rgb;
            }
        }
    }

    BufferedImage toImage() {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, width, height, pixels, 0, width);
        return image;
    }

    private boolean inside(int x, int y) {
        return x >= 0 && y >= 0 && x < width && y < height;
    }
}
