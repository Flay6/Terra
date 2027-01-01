package terra.client.render;

import terra.shared.core.SplitMix64;

/** Weiches Zufallsrauschen von 0 bis 1 für Boden, Streuung und Lichtmuster. Nur für die Darstellung. */
public final class ValueNoise {
    private final long seed;
    private final int period;

    /** @param period Anzahl der Gitterzellen, nach denen sich das Muster nahtlos wiederholt, 0 = nie */
    public ValueNoise(long seed, int period) {
        this.seed = SplitMix64.mix(seed + 0x5DEECE66DL);
        this.period = period;
    }

    public float at(float x, float y) {
        return at(x, y, period);
    }

    /** Mehrere Lagen mit jeweils doppelter Feinheit und halber Stärke. */
    public float layered(float x, float y, int layers) {
        float sum = 0;
        float weight = 0;
        float strength = 1;
        int cells = period;
        for (int i = 0; i < layers; i++) {
            sum += at(x + i * 31, y + i * 17, cells) * strength;
            weight += strength;
            strength /= 2;
            x *= 2;
            y *= 2;
            cells *= 2;
        }
        return sum / weight;
    }

    private float at(float x, float y, int cells) {
        int cellX = (int) Math.floor(x);
        int cellY = (int) Math.floor(y);
        float fx = smooth(x - cellX);
        float fy = smooth(y - cellY);
        float bottom = mix(corner(cellX, cellY, cells), corner(cellX + 1, cellY, cells), fx);
        float top = mix(corner(cellX, cellY + 1, cells), corner(cellX + 1, cellY + 1, cells), fx);
        return mix(bottom, top, fy);
    }

    private float corner(int x, int y, int cells) {
        if (cells > 0) {
            x = Math.floorMod(x, cells);
            y = Math.floorMod(y, cells);
        }
        long hash = SplitMix64.mix(seed ^ ((long) x << 32 | y & 0xffffffffL));
        return (hash >>> 40) / (float) (1 << 24);
    }

    private static float smooth(float t) {
        return t * t * (3 - 2 * t);
    }

    private static float mix(float a, float b, float t) {
        return a + (b - a) * t;
    }
}
