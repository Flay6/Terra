package terra.client.render;

/** Platz des internen Bildes im Fenster: größter ganzzahliger Faktor, mittig, Rest schwarz. */
public record PixelViewport(int x, int y, int scale) {
    public static final int WIDTH = 640;
    public static final int HEIGHT = 360;

    public static PixelViewport fit(int windowWidth, int windowHeight) {
        int scale = Math.max(1, Math.min(windowWidth / WIDTH, windowHeight / HEIGHT));
        return new PixelViewport((windowWidth - WIDTH * scale) / 2, (windowHeight - HEIGHT * scale) / 2, scale);
    }
}
