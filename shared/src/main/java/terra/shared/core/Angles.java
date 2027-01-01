package terra.shared.core;

/**
 * Winkel als ganze Zahl von 0 bis {@link #STEPS} - 1, 0 zeigt nach rechts, danach gegen den Uhrzeigersinn.
 * Sinus und Kosinus kommen aus einer Tabelle, damit Server und Vorhersage auf jedem Rechner gleich rechnen.
 */
public final class Angles {
    public static final int STEPS = 4096;
    private static final float[] COS = new float[STEPS];
    private static final float[] SIN = new float[STEPS];

    static {
        for (int i = 0; i < STEPS; i++) {
            COS[i] = (float) StrictMath.cos(2 * Math.PI * i / STEPS);
            SIN[i] = (float) StrictMath.sin(2 * Math.PI * i / STEPS);
        }
    }

    private Angles() {
    }

    public static boolean isValid(int angle) {
        return angle >= 0 && angle < STEPS;
    }

    /** Richtung des Vektors, 0 für den Nullvektor. */
    public static int of(double dx, double dy) {
        return Math.floorMod(Math.round(StrictMath.atan2(dy, dx) / (2 * Math.PI) * STEPS), STEPS);
    }

    public static float cos(int angle) {
        return COS[angle];
    }

    public static float sin(int angle) {
        return SIN[angle];
    }

    public static float toDegrees(int angle) {
        return angle * 360f / STEPS;
    }

    /** Kleinster Abstand zweier Winkel in Grad, 0 bis 180. */
    public static float degreesBetween(int a, int b) {
        int difference = Math.abs(a - b);
        return toDegrees(Math.min(difference, STEPS - difference));
    }
}
