package terra.client.render;

import java.util.List;

/** Merkt sich, wo Figuren durch das Gras gelaufen sind. Die Halme federn danach langsam zurück. */
final class Trample {
    private static final int CELL = 6;
    private static final float RADIUS = 13;
    private static final float PUSH = 8;
    private static final float RECOVERY = 1.9f;
    private static final float SWING = 7;
    /** Danach ist die Auslenkung kleiner als ein halbes Pixel. */
    private static final float DURATION = 2;

    private final int width;
    private final int height;
    private final float[] push;
    private final float[] pressedAt;

    Trample(int mapPixelWidth, int mapPixelHeight) {
        width = mapPixelWidth / CELL + 1;
        height = mapPixelHeight / CELL + 1;
        push = new float[width * height];
        pressedAt = new float[width * height];
    }

    void press(List<Figure> figures, float time) {
        for (Figure figure : figures) {
            int reach = (int) Math.ceil(RADIUS / CELL);
            int centerX = figure.x() / CELL;
            int centerY = figure.y() / CELL;
            for (int y = Math.max(0, centerY - reach); y <= Math.min(height - 1, centerY + reach); y++) {
                for (int x = Math.max(0, centerX - reach); x <= Math.min(width - 1, centerX + reach); x++) {
                    press(x, y, figure, time);
                }
            }
        }
    }

    /** Zusätzliche Auslenkung der Halmspitze in Pixeln. */
    float bendAt(int x, int y, float time) {
        int index = Math.clamp(y / CELL, 0, height - 1) * width + Math.clamp(x / CELL, 0, width - 1);
        float age = time - pressedAt[index];
        if (push[index] == 0 || age > DURATION) {
            return 0;
        }
        return push[index] * (float) (Math.exp(-age * RECOVERY) * Math.cos(age * SWING));
    }

    private void press(int x, int y, Figure figure, float time) {
        float dx = (x + 0.5f) * CELL - figure.x();
        float dy = (y + 0.5f) * CELL - figure.y();
        float distance = (float) Math.hypot(dx, dy);
        if (distance < RADIUS) {
            int index = y * width + x;
            push[index] = (dx < 0 ? -1 : 1) * PUSH * (1 - distance / RADIUS * 0.7f);
            pressedAt[index] = time;
        }
    }
}
