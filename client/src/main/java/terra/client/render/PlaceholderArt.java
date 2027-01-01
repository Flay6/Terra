package terra.client.render;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;

/** Per Code gezeichneter Ersatz für fehlende Bilddateien: eine schlichte Form in der richtigen Größe. */
final class PlaceholderArt {
    private static final int OUTLINE = 0x10292bff;
    /** Blasse Töne, je Datei ein anderer, damit sich Ersatzbilder unterscheiden lassen. */
    private static final int[] TONES = {0x9a7fb0ff, 0xb08a7fff, 0x7f9fb0ff, 0xb0a77fff, 0x7fb092ff};

    private PlaceholderArt() {
    }

    static Pixmap draw(SpriteSheet sheet) {
        Pixmap pixmap = new Pixmap(sheet.width(), sheet.height(), Pixmap.Format.RGBA8888);
        pixmap.setBlending(Pixmap.Blending.None);
        int tone = TONES[sheet.ordinal() % TONES.length];
        if (sheet.isGround()) {
            pixmap.setColor(tone);
            pixmap.fill();
            return pixmap;
        }
        pixmap.setColor(Color.CLEAR);
        pixmap.fill();
        for (int row = 0; row < sheet.rows(); row++) {
            for (int column = 0; column < sheet.columns(); column++) {
                shape(pixmap, column * sheet.frameWidth(), row * sheet.frameHeight(),
                        sheet.frameWidth(), sheet.frameHeight(), tone);
            }
        }
        return pixmap;
    }

    private static void shape(Pixmap pixmap, int left, int top, int width, int height, int tone) {
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                double distance = Math.hypot((x + 0.5) / width * 2 - 1, (y + 0.5) / height * 2 - 1);
                if (distance < 1) {
                    pixmap.drawPixel(left + x, top + y, distance > 1 - 2.5 / width ? OUTLINE : tone);
                }
            }
        }
    }
}
