package terra.client.art;

/** Waffen, Geschosse und der Schwerthieb, alle nach rechts ausgerichtet. */
final class Weapons {
    private static final int OUTLINE = 0x1d1b2a;
    private static final Ramp STEEL = new Ramp(0x6d8098, 0xa9bccb, 0xe4eef2, 0xffffff);
    private static final Ramp WOOD = new Ramp(0x4b2c20, 0x7a4a2c, 0xa8703c, 0xd29a58);
    private static final int SLASH_REACH = 39;
    private static final int GOLD = 0xf2c14a;

    private Weapons() {
    }

    static Canvas sword() {
        Canvas canvas = new Canvas(22, 9);
        canvas.fill(1, 4, 4, 1, WOOD.tone(1));
        canvas.fill(1, 3, 1, 3, GOLD);
        canvas.fill(5, 2, 2, 5, GOLD);
        canvas.fill(7, 3, 12, 1, STEEL.tone(3));
        canvas.fill(7, 4, 13, 1, STEEL.tone(2));
        canvas.fill(7, 5, 12, 1, STEEL.tone(0));
        canvas.outline(OUTLINE);
        return canvas;
    }

    static Canvas bow() {
        Canvas canvas = new Canvas(14, 24);
        for (int y = 2; y < 22; y++) {
            double bend = Math.sin((y - 2) / 19.0 * Math.PI);
            int x = 3 + (int) Math.round(bend * 7);
            canvas.fill(x, y, 2, 1, WOOD.tone(y < 11 ? 3 : 2));
            canvas.set(3, y, 0xe8e2d0);
        }
        canvas.fill(9, 10, 3, 4, WOOD.tone(1));
        canvas.outline(OUTLINE);
        return canvas;
    }

    static Canvas staff() {
        Canvas canvas = new Canvas(24, 9);
        canvas.fill(1, 4, 16, 1, WOOD.tone(3));
        canvas.fill(1, 5, 16, 1, WOOD.tone(1));
        canvas.fill(16, 2, 2, 6, GOLD);
        canvas.fill(18, 2, 4, 5, 0x3f9dff);
        canvas.fill(19, 2, 2, 2, 0xd4f3ff);
        canvas.outline(OUTLINE);
        return canvas;
    }

    static Canvas arrow() {
        Canvas canvas = new Canvas(16, 5);
        canvas.fill(2, 2, 11, 1, 0xe2b070);
        canvas.fill(0, 1, 3, 1, 0xffffff);
        canvas.fill(0, 3, 3, 1, 0xd8dce8);
        canvas.fill(12, 1, 2, 3, STEEL.tone(2));
        canvas.fill(14, 2, 2, 1, STEEL.tone(3));
        return canvas;
    }

    static Canvas powerArrow(int frame) {
        Canvas canvas = new Canvas(26, 9);
        for (int x = 0; x < 22; x++) {
            int half = x < 8 ? x / 4 : 2;
            for (int y = -half; y <= half; y++) {
                if ((x + y + frame * 2) % 4 != 0 || x > 8) {
                    canvas.set(x, 4 + y, y == 0 ? 0xffffff : 0xffd75a);
                }
            }
        }
        canvas.fill(20, 1, 2, 7, 0xffe99a);
        canvas.fill(22, 2, 2, 5, 0xfff6d0);
        canvas.fill(24, 3, 2, 3, 0xffffff);
        return canvas;
    }

    static Canvas orb(int width, int height, int frame, int dark, int light, int core) {
        Canvas canvas = new Canvas(width, height);
        double radius = width / 2.0 - 1.5 + (frame == 1 ? 0.8 : 0);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                double distance = Math.hypot(x + 0.5 - width / 2.0, y + 0.5 - height / 2.0) / radius;
                if (distance < 1) {
                    canvas.set(x, y, distance < 0.45 ? core : distance < 0.78 ? light : dark);
                }
            }
        }
        return canvas;
    }

    static Canvas fireball(int width, int height, int frame) {
        Canvas canvas = new Canvas(width, height);
        int headX = width - 9;
        int middle = height / 2;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                double tail = x < headX ? (headX - x) / (double) headX : 0;
                double flicker = Math.sin(x * 1.3 + frame * 2.1 + y) * 1.2 * tail;
                double radius = 8 * (1 - tail * 0.85) + flicker;
                double distance = Math.hypot(Math.max(0, x - headX), y + 0.5 - middle) / Math.max(0.1, radius);
                if (distance < 1) {
                    canvas.set(x, y, distance < 0.35 ? 0xfffbe0 : distance < 0.62 ? 0xffd34a
                            : distance < 0.85 ? 0xff8a26 : 0xd8401c);
                }
            }
        }
        return canvas;
    }

    /** Sichel vor der Figur, die erst wächst und dann nach außen hin ausdünnt. */
    static Canvas slash(int size, int frame) {
        Canvas canvas = new Canvas(size, size);
        double middle = size / 2.0;
        double from = new double[] {5, -30, -68, -70}[frame];
        double to = new double[] {70, 70, 62, 25}[frame];
        double inner = new double[] {19, 15, 20, 31}[frame];
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                double dx = x + 0.5 - middle;
                double dy = y + 0.5 - middle;
                double distance = Math.hypot(dx, dy);
                double angle = Math.toDegrees(Math.atan2(-dy, dx));
                if (angle < from || angle > to) {
                    continue;
                }
                double along = (angle - from) / (to - from);
                double thin = 1 - Math.pow(Math.abs(along * 2 - 1), 2);
                double start = SLASH_REACH - (SLASH_REACH - inner) * thin;
                if (distance < SLASH_REACH && distance > start) {
                    double depth = (distance - start) / (SLASH_REACH - start);
                    canvas.set(x, y, depth > 0.6 ? 0xffffff : depth > 0.28 ? 0xfff0b8 : 0xffc766);
                }
            }
        }
        return canvas;
    }
}
