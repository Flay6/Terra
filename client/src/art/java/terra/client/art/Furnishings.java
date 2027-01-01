package terra.client.art;

/** Einrichtung der Dungeons: Tore, Stacheln, Truhen, Runensteine und Portale. */
final class Furnishings {
    private static final Ramp IRON = new Ramp(0x3c4a58, 0x66788a, 0x9fb0bd, 0xdfe9ee);
    private static final Ramp WOOD = new Ramp(0x4b2c20, 0x6e422a, 0x93602f, 0xbd8544);
    private static final int GOLD = 0xf2c14a;
    private static final int GOLD_DARK = 0xb07a2a;
    private static final int HOLE = 0x2c2624;
    private static final Ramp MAGIC = new Ramp(0x1d6f9c, 0x2fb2d6, 0x7feaf2, 0xe8ffff);

    private Furnishings() {
    }

    /** Dornenranken, die einen Gang versperren. Nebeneinander ergeben sie eine dichte Hecke. */
    static Canvas gate(int width, int height, long seed) {
        Canvas canvas = new Canvas(width, height);
        for (int stem = 0; stem < 4; stem++) {
            int base = 3 + stem * 4;
            for (int y = height - 2; y > 2 + (stem * 5 + seed) % 5; y--) {
                int x = base + (int) Math.round(Math.sin(y * 0.33 + stem * 1.9 + seed) * 2);
                canvas.set(x, y, Ramp.BARK.tone(3));
                canvas.set(x + 1, y, Ramp.BARK.tone(1));
                if ((y + stem * 2) % 6 == 0) {
                    int side = (y / 6 + stem) % 2 == 0 ? -1 : 2;
                    canvas.set(x + side, y, 0xe06a7c);
                    canvas.set(x + side, y - 1, 0xf7b0b0);
                }
            }
        }
        for (int y : new int[] {8, 18}) {
            for (int x = 1; x < width - 1; x++) {
                int bow = (int) Math.round(Math.sin(x * 0.5 + seed + y) * 1.5);
                canvas.set(x, y + bow, Ramp.BARK.tone(4));
                canvas.set(x, y + bow + 1, Ramp.BARK.tone(1));
            }
        }
        for (int i = 0; i < 6; i++) {
            int x = (int) Math.floorMod(seed * 7 + i * 11L, (long) width - 4) + 1;
            int y = (int) Math.floorMod(seed * 5 + i * 7L, (long) height - 8) + 3;
            canvas.fill(x, y, 3, 2, Ramp.OAK.tone(3));
            canvas.set(x + 1, y, Ramp.OAK.tone(5));
        }
        canvas.outline(Ramp.OUTLINE);
        return canvas;
    }

    /** Steinplatte mit vier Löchern, von oben gesehen. */
    static Canvas spikes(int size, int frame) {
        Canvas canvas = new Canvas(size, size);
        canvas.fill(0, 0, size, size, Ramp.STONE.tone(2));
        canvas.fill(0, 0, size, 1, Ramp.STONE.tone(4));
        canvas.fill(0, 0, 1, size, Ramp.STONE.tone(3));
        canvas.fill(0, size - 1, size, 1, Ramp.STONE.tone(0));
        canvas.fill(size - 1, 0, 1, size, Ramp.STONE.tone(1));
        for (int i = 0; i < 9; i++) {
            canvas.set(1 + i * 5 % 14, 1 + i * 9 % 14, Ramp.STONE.tone(i % 2 == 0 ? 3 : 1));
        }
        int length = new int[] {0, 2, 4, 7}[frame];
        for (int row = 0; row < 2; row++) {
            for (int column = 0; column < 2; column++) {
                int x = 3 + column * 7;
                int y = 6 + row * 7;
                canvas.fill(x, y, 3, 2, HOLE);
                if (frame > 0) {
                    // Roter Rand als Warnung, die Klingen allein gehen im Halbdunkel unter.
                    canvas.fill(x - 1, y - 1, 5, 4, 0xa8382c);
                    canvas.fill(x, y, 3, 2, 0x4a1714);
                }
                for (int i = 0; i < length; i++) {
                    boolean tip = i >= length - 2;
                    canvas.set(x + 1, y - i, 0xffffff);
                    if (!tip) {
                        canvas.set(x, y - i, IRON.tone(3));
                        canvas.set(x + 2, y - i, IRON.tone(0));
                    }
                }
            }
        }
        return canvas;
    }

    static Canvas chest(int width, int height, boolean open) {
        Canvas canvas = new Canvas(width, height);
        int left = 2;
        int right = width - 3;
        int lidTop = open ? 2 : 5;
        for (int y = 11; y < height - 2; y++) {
            for (int x = left; x <= right; x++) {
                canvas.set(x, y, WOOD.tone(y % 4 == 2 ? 0 : x < 7 ? 3 : x < 16 ? 2 : 1));
            }
        }
        if (open) {
            canvas.fill(left, lidTop, right - left + 1, 5, WOOD.tone(1));
            canvas.fill(left, lidTop, right - left + 1, 1, WOOD.tone(3));
            canvas.fill(left, lidTop + 5, right - left + 1, 4, HOLE);
        } else {
            for (int y = lidTop; y < 11; y++) {
                int inset = y == lidTop ? 2 : y == lidTop + 1 ? 1 : 0;
                for (int x = left + inset; x <= right - inset; x++) {
                    canvas.set(x, y, WOOD.tone(y < 7 ? 3 : x < 15 ? 2 : 1));
                }
            }
            canvas.fill(left, 11, right - left + 1, 1, WOOD.tone(0));
        }
        for (int x : new int[] {left + 2, right - 3}) {
            for (int y = lidTop; y < height - 2; y++) {
                if (canvas.filled(x, y) && canvas.get(x, y) != (0xff000000 | HOLE)) {
                    canvas.set(x, y, GOLD);
                    canvas.set(x + 1, y, GOLD_DARK);
                }
            }
        }
        if (!open) {
            canvas.fill(width / 2 - 2, 10, 4, 4, GOLD);
            canvas.set(width / 2 - 1, 12, HOLE);
            canvas.set(width / 2, 12, HOLE);
        }
        canvas.outline(Ramp.OUTLINE);
        return canvas;
    }

    static Canvas rune(int width, int height, long seed, boolean on) {
        Canvas canvas = new Canvas(width, height);
        double center = (width - 1) / 2.0;
        for (int y = 2; y < height - 2; y++) {
            double half = y < 9 ? 3 + Math.sqrt(y - 2) * 1.5 : 7.2 + (y > height - 6 ? 1 : 0);
            for (int x = (int) Math.ceil(center - half); x <= center + half; x++) {
                double light = 0.72 - (x - center) * 0.055 - y * 0.008 + ((x * 7 + y * 13 + seed) % 5 - 2) * 0.03;
                canvas.set(x, y, Ramp.STONE.at(Math.clamp(light, 0, 0.99)));
            }
        }
        for (int i = 0; i < 5; i++) {
            canvas.fill(3 + i * 3, height - 5 - i % 2, 2, 2, Ramp.MOSS.tone(2 + i % 3));
        }
        canvas.draw(sign(on ? MAGIC.tone(3) : Ramp.STONE.tone(0), on ? MAGIC.tone(1) : Ramp.STONE.tone(1)),
                width / 2 - 5, 7);
        canvas.outline(Ramp.OUTLINE);
        return canvas;
    }

    /** Nur das Zeichen, es liegt leuchtend über dem Stein. */
    static Canvas runeGlow(int frame) {
        int[][] colors = {{MAGIC.tone(3), MAGIC.tone(1)}, {MAGIC.tone(2), MAGIC.tone(1)}, {MAGIC.tone(3), MAGIC.tone(2)}};
        return sign(colors[frame][0], colors[frame][1]);
    }

    private static Canvas sign(int light, int dark) {
        Canvas canvas = new Canvas(10, 14);
        for (int i = 0; i < 4; i++) {
            canvas.set(4 - i, 1 + i, light);
            canvas.set(5 + i, 1 + i, light);
            canvas.set(1 + i, 5 + i, dark);
            canvas.set(8 - i, 5 + i, dark);
        }
        canvas.fill(4, 3, 2, 10, light);
        canvas.fill(2, 11, 6, 1, dark);
        return canvas;
    }

    /** Steinbogen ohne das Leuchten darin. */
    static Canvas portal(int width, int height) {
        Canvas canvas = new Canvas(width, height);
        double center = (width - 1) / 2.0;
        for (int y = 1; y < height - 1; y++) {
            for (int x = 1; x < width - 1; x++) {
                double outer = shape(x - center, y, 22, 22);
                double inner = shape(x - center, y, 14, 22);
                if (outer > 1) {
                    continue;
                }
                if (inner < 1 && y < height - 4) {
                    canvas.set(x, y, y % 3 == 0 && (x + y) % 4 == 0 ? 0x23405a : 0x172c40);
                    continue;
                }
                double angle = y < 22 ? Math.toDegrees(Math.atan2(22 - y, x - center)) : 0;
                boolean joint = y < 22 ? Math.floorMod((int) angle, 30) < 3 : (y - 22) % 8 == 0;
                double light = 0.66 - (x - center) * 0.011 - y * 0.004 + (x * 5 + y * 11) % 7 * 0.02;
                canvas.set(x, y, joint ? Ramp.STONE.tone(0) : Ramp.STONE.at(Math.clamp(light, 0, 0.99)));
            }
        }
        for (int i = 0; i < 7; i++) {
            int x = i < 4 ? 3 + i : width - 11 + i;
            canvas.fill(x, height - 8 + i % 3, 2, 3, Ramp.MOSS.tone(2 + i % 3));
        }
        canvas.fill(width / 2 - 2, 2, 4, 5, GOLD);
        canvas.fill(width / 2 - 1, 3, 2, 3, MAGIC.tone(2));
        canvas.outline(Ramp.OUTLINE);
        return canvas;
    }

    /** Unter 1 innerhalb eines Bogens: oben Halbkreis, darunter senkrechte Seiten. */
    private static double shape(double dx, int y, double radius, int middle) {
        return y < middle ? Math.hypot(dx, middle - y) / radius : Math.abs(dx) / radius;
    }

    /** Wirbel im Bogen. */
    static Canvas portalGlow(int width, int height, int frame, int frames) {
        Canvas canvas = new Canvas(width, height);
        double cx = (width - 1) / 2.0;
        double cy = height / 2.0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (shape(x - cx, y, 13.5, 14) > 1) {
                    continue;
                }
                double dx = (x - cx) / 14;
                double dy = (y - cy) / 18;
                double distance = Math.hypot(dx, dy);
                double turn = Math.atan2(dy, dx) * 2 + distance * 7 - 2 * Math.PI * frame / frames;
                double light = 0.55 + 0.35 * Math.sin(turn) - distance * 0.25;
                canvas.set(x, y, MAGIC.at(Math.clamp(light, 0, 0.99)));
            }
        }
        return canvas;
    }
}
