package terra.shared.core;

/** Zufallsgenerator mit festgelegtem Algorithmus: gleicher Seed ergibt überall die gleiche Folge. */
public final class SplitMix64 {
    private static final long GAMMA = 0x9E3779B97F4A7C15L;

    private long state;

    public SplitMix64(long seed) {
        this.state = seed;
    }

    /** Unabhängiger Zufallsstrom je Zweck, damit Änderungen an einem die anderen nicht verschieben. */
    public static SplitMix64 stream(long seed, long purpose) {
        return new SplitMix64(mix(seed ^ mix(purpose + GAMMA)));
    }

    public static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    public long nextLong() {
        state += GAMMA;
        return mix(state);
    }

    /** Ganzzahl von 0 bis {@code bound - 1}. */
    public int nextInt(int bound) {
        if (bound <= 0) {
            throw new IllegalArgumentException("Grenze muss positiv sein: " + bound);
        }
        return (int) (((nextLong() >>> 32) * bound) >>> 32);
    }

    /** Ganzzahl von {@code min} bis einschließlich {@code max}. */
    public int nextInt(int min, int max) {
        return min + nextInt(max - min + 1);
    }

    /** Kommazahl von 0 bis unter 1. */
    public double nextDouble() {
        return (nextLong() >>> 11) * 0x1.0p-53;
    }
}
