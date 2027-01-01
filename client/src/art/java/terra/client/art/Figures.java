package terra.client.art;

/** Spielfiguren mit vier Laufphasen und kleine Tiere. */
final class Figures {
    static final int WIDTH = 24;
    static final int HEIGHT = 32;

    private static final int OUTLINE = 0x1d1b2a;
    private static final Ramp SKIN = new Ramp(0xa8624a, 0xd39468, 0xf0bd8c, 0xfbdcb0);
    private static final Ramp LEATHER = new Ramp(0x3c2a26, 0x5b3d2f, 0x7d573c, 0xa37a4d);
    /** Haare je Spielerplatz. */
    private static final Ramp[] HAIR = {
        new Ramp(0x4a2a22, 0x6f3f2a, 0x98603a, 0xc08a52),
        new Ramp(0x9a6a2c, 0xc79440, 0xe6c060, 0xf8e298),
        new Ramp(0x1f1c28, 0x352f3c, 0x524a56, 0x7a707c),
        new Ramp(0x6b2c22, 0x9c432a, 0xc9683a, 0xe89a5c),
    };
    /** Kleidung je Spielerplatz: Rot, Blau, Gelb, Violett. */
    private static final Ramp[] CLOTH = {
        new Ramp(0x7a1f2b, 0xb02f35, 0xdb4d42, 0xf58468),
        new Ramp(0x1f3a7d, 0x2b5cb4, 0x4488dd, 0x83bdf5),
        new Ramp(0x9a5f17, 0xd0902a, 0xf2bd3c, 0xffe27e),
        new Ramp(0x4c2a7c, 0x7443b0, 0x9f68d8, 0xcd9ff2),
    };

    private Figures() {
    }

    /** Ansicht 0 von vorn, 1 nach links, 2 nach rechts, 3 von hinten. */
    static Canvas player(int slot, int view, int frame) {
        Canvas canvas = new Canvas(WIDTH, HEIGHT);
        if (view == 1 || view == 2) {
            side(canvas, slot, frame);
        } else {
            frontOrBack(canvas, slot, frame, view == 3);
        }
        canvas.outline(OUTLINE);
        return view == 2 ? mirror(canvas) : canvas;
    }

    private static void frontOrBack(Canvas canvas, int slot, int frame, boolean back) {
        Ramp cloth = CLOTH[slot];
        int bob = frame % 2;
        int leftLift = frame == 1 ? 2 : 0;
        int rightLift = frame == 3 ? 2 : 0;
        leg(canvas, 8, 22, 6 - leftLift);
        leg(canvas, 13, 22, 6 - rightLift);
        int top = 14 + bob;
        for (int y = top; y < top + 10; y++) {
            int half = 4 + (y - top) / 4;
            for (int x = 12 - half; x < 12 + half; x++) {
                double light = 0.72 - (x - 12 + half) / (2.0 * half) * 0.5 - (y - top) * 0.02;
                canvas.set(x, y, cloth.at(light));
            }
        }
        int swing = frame == 1 ? 1 : frame == 3 ? -1 : 0;
        arm(canvas, cloth, 5, top + 1 + swing, 2);
        arm(canvas, cloth, 17, top + 1 - swing, 1);
        if (back) {
            for (int y = top; y < top + 11; y++) {
                int half = 5 + (y - top) / 5;
                for (int x = 12 - half; x < 12 + half; x++) {
                    int fold = (x + (y - top) / 5) % 4 == 0 ? 1 : 0;
                    canvas.set(x, y, cloth.tone((x < 10 ? 3 : x < 15 ? 2 : 1) - fold));
                }
            }
        } else {
            canvas.fill(8, top + 6, 8, 2, LEATHER.tone(1));
            canvas.fill(11, top + 6, 2, 2, 0xe8c45c);
            canvas.fill(11, top + 2, 1, 4, cloth.tone(0));
        }
        head(canvas, slot, 12, 2 + bob, back ? 3 : 0);
        canvas.fill(8, top - 1, 8, 2, cloth.tone(3));
        canvas.fill(13, top, 3, 1, cloth.tone(1));
    }

    private static void side(Canvas canvas, int slot, int frame) {
        Ramp cloth = CLOTH[slot];
        int bob = frame % 2;
        int stride = frame == 1 ? 3 : frame == 3 ? -3 : 0;
        leg(canvas, 11 + stride, 22, stride == 0 ? 6 : 5);
        leg(canvas, 10 - stride, 22, 6);
        int top = 14 + bob;
        for (int y = top; y < top + 11; y++) {
            int trail = 15 + (y - top) / 3 + (bob == 1 ? (y - top) / 5 : 0);
            for (int x = 13; x < trail; x++) {
                canvas.set(x, y, cloth.tone(x == trail - 1 ? 0 : 1));
            }
        }
        for (int y = top; y < top + 10; y++) {
            for (int x = 8; x < 15; x++) {
                canvas.set(x, y, cloth.at(0.8 - (x - 8) * 0.07 - (y - top) * 0.02));
            }
        }
        canvas.fill(8, top + 6, 7, 2, LEATHER.tone(1));
        arm(canvas, cloth, 10 - stride / 2, top + 1, 2);
        head(canvas, slot, 11, 2 + bob, 1);
        canvas.fill(8, top - 1, 8, 2, cloth.tone(3));
        canvas.fill(13, top, 4, 1, cloth.tone(1));
    }

    private static void leg(Canvas canvas, int x, int top, int length) {
        for (int i = 0; i < length; i++) {
            boolean boot = i >= length - 4;
            canvas.set(x, top + i, LEATHER.tone(boot ? 2 : 1));
            canvas.set(x + 1, top + i, LEATHER.tone(1));
            canvas.set(x + 2, top + i, LEATHER.tone(0));
        }
    }

    private static void arm(Canvas canvas, Ramp cloth, int x, int top, int tone) {
        canvas.fill(x, top, 2, 6, cloth.tone(tone));
        canvas.fill(x, top + 6, 2, 2, SKIN.tone(tone));
        canvas.fill(x + 1, top, 1, 6, cloth.tone(tone - 1));
    }

    private static void head(Canvas canvas, int slot, int centerX, int top, int view) {
        Ramp hair = HAIR[slot];
        for (int y = 0; y < 12; y++) {
            for (int x = -6; x < 6; x++) {
                double dx = (x + 0.5) / 6.1;
                double dy = (y + 0.5 - 6) / 6.1;
                if (dx * dx + dy * dy > 1) {
                    continue;
                }
                double light = 0.62 - 0.28 * dx - 0.3 * dy;
                boolean face = view == 0 ? y > 5 && Math.abs(x + 0.5) < 4.6 : view == 1 && y > 5 && x < 1;
                boolean strand = (x * 3 + y) % 5 == 0;
                canvas.set(centerX + x, top + y, face
                        ? SKIN.at(Math.clamp(light + 0.16, 0, 0.99))
                        : hair.at(Math.clamp(light - (strand ? 0.2 : 0), 0, 0.99)));
            }
        }
        if (view == 0) {
            canvas.fill(centerX - 3, top + 7, 1, 2, 0x2a2036);
            canvas.fill(centerX + 2, top + 7, 1, 2, 0x2a2036);
            canvas.set(centerX - 2, top + 5, hair.tone(1));
            canvas.set(centerX + 1, top + 5, hair.tone(2));
            canvas.set(centerX - 4, top + 9, 0xe89a7a);
            canvas.set(centerX + 3, top + 9, 0xe08a6c);
        } else if (view == 1) {
            canvas.fill(centerX - 4, top + 7, 1, 2, 0x2a2036);
            canvas.set(centerX - 3, top + 9, 0xe89a7a);
        }
    }

    private static Canvas mirror(Canvas source) {
        Canvas result = new Canvas(source.width, source.height);
        for (int y = 0; y < source.height; y++) {
            for (int x = 0; x < source.width; x++) {
                if (source.filled(x, y)) {
                    result.set(source.width - 1 - x, y, source.get(x, y));
                }
            }
        }
        return result;
    }

    static Canvas butterfly(int kind, int frame) {
        int[][] colors = {{0xfff4d8, 0xe8c890}, {0xffb84a, 0xd9722e}, {0x9cc8ff, 0x5a7fe0}};
        Canvas canvas = new Canvas(9, 8);
        int span = frame == 0 ? 3 : frame == 1 ? 2 : 1;
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 1; i <= span; i++) {
                canvas.fill(4 + side * i, 2 - (i > 1 ? 1 : 0) + (frame == 2 ? -1 : 0), 1, 3, colors[kind][0]);
                canvas.fill(4 + side * i, 5 - (frame == 2 ? 1 : 0), 1, i == 3 ? 1 : 2, colors[kind][1]);
            }
        }
        canvas.fill(4, 2, 1, 5, 0x35283a);
        return canvas;
    }

    static Canvas leaf(int kind, int frame) {
        int[][] colors = {{0x9cc24a, 0x5f8f3a}, {0xe0a63e, 0xa8682c}};
        int[][][] shapes = {
            {{1, 3}, {2, 2}, {2, 3}, {3, 2}, {3, 1}, {4, 1}},
            {{1, 2}, {2, 2}, {3, 2}, {4, 3}, {2, 3}},
            {{1, 1}, {2, 1}, {2, 2}, {3, 2}, {3, 3}, {4, 3}},
            {{2, 1}, {2, 2}, {3, 2}, {3, 3}, {2, 4}},
        };
        Canvas canvas = new Canvas(6, 6);
        for (int i = 0; i < shapes[frame].length; i++) {
            canvas.set(shapes[frame][i][0], shapes[frame][i][1], colors[kind][i % 3 == 2 ? 1 : 0]);
        }
        return canvas;
    }
}
