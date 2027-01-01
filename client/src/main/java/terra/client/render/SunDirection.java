package terra.client.render;

/**
 * Richtung, in die Schatten fallen und Sonnenstrahlen laufen, in Pixeln je Pixel Höhe. Die Sonne steht
 * immer hinter der Szene, deshalb zeigt y nach unten und niemand wird von seinem eigenen Schatten verdeckt.
 */
record SunDirection(float x, float y) {
    static final double SUNRISE = 5.5;
    static final double SUNSET = 20.5;
    /** Mondlicht und Orte ohne Tageszeit. */
    static final SunDirection FIXED = new SunDirection(0.8f, -0.5f);

    static SunDirection at(double hour) {
        if (hour < SUNRISE || hour > SUNSET) {
            return FIXED;
        }
        double day = (hour - SUNRISE) / (SUNSET - SUNRISE);
        return new SunDirection((float) (1.35 - 2.7 * day), (float) (-0.45 - 0.2 * Math.sin(Math.PI * day)));
    }
}
