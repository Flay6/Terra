package terra.client.art;

/**
 * Gegner. Warme Rot- und Magentatöne kommen in der Landschaft nicht vor, so fallen sie im Grün sofort auf.
 * Spalten: 0 bis 3 Laufen, 4 Ausholen, 5 Zuschlagen.
 */
final class Creatures {
    private static final int SIZE = 32;
    private static final int WINDUP = 4;
    private static final int STRIKE = 5;
    private static final int OUTLINE = 0x24081c;
    private static final Ramp HIDE = new Ramp(0x5c1228, 0x8f1d2e, 0xc93832, 0xf0673c, 0xffa65c);
    private static final Ramp THORN = new Ramp(0x8c6a58, 0xe0c49a, 0xfff2cf);
    private static final Ramp CAP = new Ramp(0x701458, 0xa62384, 0xdc44ac, 0xff80cc, 0xffc0e6);
    private static final Ramp STALK = new Ramp(0x8a6a80, 0xc9a8b4, 0xf0dcd4, 0xfff6ea);
    private static final int EYE = 0xffe84a;
    private static final int EYE_ANGRY = 0xffffff;

    private Creatures() {
    }

    /** Dornling: gedrungener Nahkämpfer mit Stacheln auf dem Rücken. */
    static Canvas thornling(int frame, boolean right) {
        Canvas canvas = new Canvas(SIZE, SIZE);
        int bob = frame < WINDUP ? frame % 2 : 0;
        int lean = frame == WINDUP ? 3 : frame == STRIKE ? -3 : 0;
        int centerX = 16 + lean;
        int centerY = 18 + bob + (frame == WINDUP ? -1 : frame == STRIKE ? 2 : 0);
        int step = frame == 1 ? 1 : frame == 3 ? -1 : 0;
        foot(canvas, 10 + step * 2, 26 - Math.max(0, step));
        foot(canvas, 19 - step * 2, 26 - Math.max(0, -step));
        for (int i = 0; i < 6; i++) {
            double angle = Math.toRadians(5 + i * 29);
            spike(canvas, centerX + 2 + Math.cos(angle) * 9, centerY - Math.sin(angle) * 8, angle,
                    frame == WINDUP ? 7 : 5);
        }
        ball(canvas, centerX, centerY, 10.5, 8.5, HIDE);
        // Helle Schnauze mit Zähnen, beim Zuschlagen weit offen.
        int mouth = frame == STRIKE ? 4 : frame == WINDUP ? 3 : 1;
        canvas.fill(centerX - 9, centerY + 2, 8, mouth, 0x3a0818);
        for (int x = centerX - 9; x < centerX - 1; x += 2) {
            canvas.set(x, centerY + 2, 0xfff2cf);
            if (mouth > 2) {
                canvas.set(x + 1, centerY + 1 + mouth, 0xfff2cf);
            }
        }
        eyes(canvas, centerX - 7, centerY - 3, frame >= WINDUP);
        // Klauen: beim Ausholen hoch über dem Kopf.
        int clawY = frame == WINDUP ? centerY - 12 : frame == STRIKE ? centerY + 2 : centerY + 3;
        int clawX = frame == WINDUP ? centerX - 9 : centerX - 11;
        claw(canvas, clawX, clawY);
        if (frame == WINDUP) {
            claw(canvas, clawX + 14, clawY + 1);
        }
        canvas.outline(OUTLINE);
        return right ? Figures.mirror(canvas) : canvas;
    }

    /** Sporling: Pilz auf dünnem Stiel, der aus der Ferne Sporen spuckt. */
    static Canvas sporeling(int frame, boolean right) {
        Canvas canvas = new Canvas(SIZE, SIZE);
        int bob = frame < WINDUP ? frame % 2 : 0;
        int lean = frame == WINDUP ? 1 : frame == STRIKE ? -3 : 0;
        int puff = frame == WINDUP ? 1 : frame == STRIKE ? -1 : 0;
        int step = frame == 1 ? 1 : frame == 3 ? -1 : 0;
        foot(canvas, 11 + step * 2, 26 - Math.max(0, step));
        foot(canvas, 17 - step * 2, 26 - Math.max(0, -step));
        for (int y = 16 + bob; y < 27; y++) {
            for (int x = 11; x < 21; x++) {
                canvas.set(x + lean * (27 - y) / 10, y, STALK.at(0.95 - (x - 11) * 0.08));
            }
        }
        int capX = 16 + lean;
        int capY = 13 + bob - Math.max(0, puff) / 2;
        for (int y = -10 - puff; y <= 3; y++) {
            for (int x = -14 - puff; x <= 14 + puff; x++) {
                double width = 13.5 + puff;
                double height = y < 0 ? 9.5 + puff : 4;
                double distance = Math.hypot(x / width, y / height);
                if (distance < 1) {
                    double light = 0.62 - 0.025 * x - 0.035 * y - (y > 1 ? 0.3 : 0);
                    canvas.set(capX + x, capY + y, CAP.at(Math.clamp(light, 0, 0.99)));
                }
            }
        }
        spot(canvas, capX - 6, capY - 4, 2);
        spot(canvas, capX + 2, capY - 7, 2);
        spot(canvas, capX + 7, capY - 2, 1);
        eyes(canvas, 12 + lean * 6 / 10, 19 + bob, frame >= WINDUP);
        int mouth = frame == STRIKE ? 3 : frame == WINDUP ? 1 : 2;
        canvas.fill(12 + lean * 3 / 10, 24, mouth, mouth, 0x3a0830);
        canvas.outline(OUTLINE);
        return right ? Figures.mirror(canvas) : canvas;
    }

    private static void ball(Canvas canvas, int centerX, int centerY, double radiusX, double radiusY, Ramp ramp) {
        for (int y = (int) -radiusY; y <= radiusY; y++) {
            for (int x = (int) -radiusX; x <= radiusX; x++) {
                double distance = Math.hypot(x / radiusX, y / radiusY);
                if (distance < 1) {
                    boolean bark = (x * 2 + y * 3) % 7 == 0;
                    double light = 0.6 - 0.035 * x - 0.05 * y - (bark ? 0.18 : 0);
                    canvas.set(centerX + x, centerY + y, ramp.at(Math.clamp(light, 0, 0.99)));
                }
            }
        }
    }

    private static void spike(Canvas canvas, double x, double y, double angle, int length) {
        for (int i = -2; i < length; i++) {
            int px = (int) Math.round(x + Math.cos(angle) * i);
            int py = (int) Math.round(y - Math.sin(angle) * i);
            canvas.set(px, py, THORN.tone(i * 3 / length));
            if (i < length - 2) {
                canvas.set(px + 1, py, THORN.tone(0));
            }
        }
    }

    private static void claw(Canvas canvas, int x, int y) {
        canvas.fill(x, y, 4, 4, HIDE.tone(3));
        canvas.fill(x, y + 3, 4, 1, HIDE.tone(1));
        for (int i = 0; i < 3; i++) {
            canvas.set(x - 1, y + i * 2 - 1, THORN.tone(2));
        }
    }

    private static void foot(Canvas canvas, int x, int y) {
        canvas.fill(x, y - 2, 4, 3, 0x6a2432);
        canvas.fill(x, y - 2, 4, 1, 0x8c3a3e);
    }

    private static void eyes(Canvas canvas, int x, int y, boolean angry) {
        int color = angry ? EYE_ANGRY : EYE;
        canvas.fill(x - 1, y - 1, 9, 4, 0x3a0818);
        canvas.fill(x, y, 2, 2, color);
        canvas.fill(x + 5, y, 2, 2, color);
    }

    private static void spot(Canvas canvas, int x, int y, int radius) {
        for (int dy = -radius; dy <= radius; dy++) {
            for (int dx = -radius; dx <= radius; dx++) {
                if (dx * dx + dy * dy <= radius * radius && canvas.filled(x + dx, y + dy)) {
                    canvas.set(x + dx, y + dy, dy > 0 ? 0xffd6ec : 0xfff6fb);
                }
            }
        }
    }
}
