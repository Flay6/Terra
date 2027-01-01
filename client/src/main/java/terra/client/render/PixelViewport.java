package terra.client.render;

import terra.shared.core.GameConstants;

/** Platz des internen Bildes im Fenster: größter ganzzahliger Faktor, mittig, Rest schwarz. */
public record PixelViewport(int x, int y, int scale) {
    public static final int WIDTH = GameConstants.VIEW_WIDTH;
    public static final int HEIGHT = GameConstants.VIEW_HEIGHT;

    public static PixelViewport fit(int windowWidth, int windowHeight) {
        int scale = Math.max(1, Math.min(windowWidth / WIDTH, windowHeight / HEIGHT));
        return new PixelViewport((windowWidth - WIDTH * scale) / 2, (windowHeight - HEIGHT * scale) / 2, scale);
    }

    /** Stelle im internen Bild von links zu einer Fensterspalte. */
    public float imageX(int windowX) {
        return (float) (windowX - x) / scale;
    }

    /** Stelle im internen Bild von unten zu einer Fensterzeile, die von oben zählt. */
    public float imageY(int windowY, int windowHeight) {
        return (float) (windowHeight - 1 - windowY - y) / scale;
    }
}
