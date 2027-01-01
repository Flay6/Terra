package terra.client.render;

/** Wind aus Westen mit Böen, die als breite Wellen über die Karte ziehen. */
final class Wind {
    private Wind() {
    }

    /** Stärke der Böe an dieser Stelle, 0 bis 1. */
    static float gust(float x, float y, float time) {
        double bow = 1.8 * Math.sin(y * 0.012 + time * 0.11);
        double wide = Math.sin(x * 0.0125 + y * 0.005 - time * 1.25 + bow);
        double narrow = Math.sin(x * 0.031 - y * 0.011 - time * 2.1);
        double strength = Math.max(0, 0.72 * wide + 0.28 * narrow);
        return (float) (strength * strength);
    }

    /** Auslenkung nach rechts, etwa -0,3 bis 1,3. */
    static float sway(float x, float y, float time, float gust) {
        double idle = 0.26 * Math.sin(time * 1.9 + x * 0.11 + y * 0.07);
        double shiver = 0.22 * Math.sin(time * 7.3 + x * 0.27 + y * 0.19);
        return (float) (idle + gust * (1 + shiver));
    }
}
