package terra.client.render;

import terra.shared.data.DataException;

/**
 * Lichtstimmung eines Augenblicks oder Ortes. Farben sind Rot, Grün, Blau; 1 lässt die Grafik unverändert.
 *
 * @param ambient    Licht im Schatten
 * @param sun        zusätzliches Licht in der Sonne oder im Mondschein
 * @param tint       Farbton der Farbkorrektur
 * @param rays       Stärke der Sonnenstrahlen
 * @param fog        Nebel in den Strahlen
 * @param darkness   0 am Tag, 1 in der Nacht: Stärke der Punktlichter und Glühwürmchen
 * @param saturation Farbsättigung, 1 = unverändert
 * @param contrast   Kontrast, 1 = unverändert
 */
record LightMood(float[] ambient, float[] sun, float[] tint, float rays, float fog, float darkness,
                 float saturation, float contrast) {
    static LightMood mix(LightMood a, LightMood b, float t) {
        return new LightMood(mix(a.ambient, b.ambient, t), mix(a.sun, b.sun, t), mix(a.tint, b.tint, t),
                mix(a.rays, b.rays, t), mix(a.fog, b.fog, t), mix(a.darkness, b.darkness, t),
                mix(a.saturation, b.saturation, t), mix(a.contrast, b.contrast, t));
    }

    void validate(String name) {
        for (float[] color : new float[][] {ambient, sun, tint}) {
            require(color != null && color.length == 3, name);
            for (float value : color) {
                require(value >= 0 && value <= 2, name);
            }
        }
        require(rays >= 0 && rays <= 2 && fog >= 0 && fog <= 2 && darkness >= 0 && darkness <= 1, name);
        require(saturation >= 0 && saturation <= 2 && contrast > 0 && contrast <= 2, name);
    }

    private static void require(boolean condition, String name) {
        if (!condition) {
            throw new DataException("moods.json: Werte fehlen oder sind außerhalb der Grenzen bei " + name);
        }
    }

    private static float mix(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float[] mix(float[] a, float[] b, float t) {
        return new float[] {mix(a[0], b[0], t), mix(a[1], b[1], t), mix(a[2], b[2], t)};
    }
}
