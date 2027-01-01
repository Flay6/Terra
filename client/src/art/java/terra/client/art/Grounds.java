package terra.client.art;

import terra.client.render.ValueNoise;
import terra.shared.core.SplitMix64;

/** Nahtlos wiederholbare Bodenflächen. */
final class Grounds {
    static final int SIZE = 256;

    private Grounds() {
    }

    static Canvas grass(long seed, Ramp ramp, double base) {
        Canvas canvas = blotches(seed, ramp, base, 0.5);
        SplitMix64 random = new SplitMix64(seed);
        for (int i = 0; i < 2600; i++) {
            int x = random.nextInt(SIZE);
            int y = random.nextInt(SIZE);
            double light = base + (i % 3 == 0 ? 0.27 : i % 3 == 1 ? 0.12 : -0.2);
            int length = random.nextInt(1, 3);
            int lean = random.nextInt(-1, 1);
            for (int j = 0; j < length; j++) {
                wrap(canvas, x + (j > 1 ? lean : 0), y - j, ramp.at(light + j * 0.05));
            }
        }
        return canvas;
    }

    static Canvas earth(long seed) {
        Canvas canvas = blotches(seed, Ramp.EARTH, 0.52, 0.42);
        SplitMix64 random = new SplitMix64(seed);
        for (int i = 0; i < 420; i++) {
            int x = random.nextInt(SIZE);
            int y = random.nextInt(SIZE);
            int length = random.nextInt(1, 4);
            for (int j = 0; j < length; j++) {
                wrap(canvas, x + j, y + j / 2, Ramp.EARTH.tone(1));
            }
        }
        for (int i = 0; i < 260; i++) {
            int x = random.nextInt(SIZE);
            int y = random.nextInt(SIZE);
            int size = random.nextInt(1, 3);
            for (int j = 0; j < size; j++) {
                wrap(canvas, x + j, y, 0xcdbf9c);
                wrap(canvas, x + j, y + 1, 0x9c8c70);
                wrap(canvas, x + j, y + 2, 0x5d4b3a);
            }
        }
        return canvas;
    }

    static Canvas forest(long seed) {
        Ramp soil = new Ramp(0x24402f, 0x2f5034, 0x3f6238, 0x54733c, 0x6d8543);
        Canvas canvas = blotches(seed, soil, 0.42, 0.55);
        SplitMix64 random = new SplitMix64(seed);
        int[] litter = {0x8a6a35, 0xa9803b, 0x6f4f30, 0x7f8a40, 0x3a5a33, 0x2b4a33};
        for (int i = 0; i < 2200; i++) {
            int x = random.nextInt(SIZE);
            int y = random.nextInt(SIZE);
            int color = litter[i % 3 == 0 ? random.nextInt(4) : random.nextInt(4, 5)];
            wrap(canvas, x, y, color);
            wrap(canvas, x + 1, y, color);
            wrap(canvas, x + random.nextInt(2), y - 1, color);
        }
        return canvas;
    }

    static Canvas shore(long seed) {
        Ramp sand = new Ramp(0x5b5a42, 0x77704d, 0x928659, 0xab9c68, 0xc4b57e);
        Canvas canvas = blotches(seed, sand, 0.5, 0.4);
        SplitMix64 random = new SplitMix64(seed);
        for (int i = 0; i < 700; i++) {
            wrap(canvas, random.nextInt(SIZE), random.nextInt(SIZE), sand.tone(random.nextInt(5)));
        }
        return canvas;
    }

    /** Grund unter Wasser; die Wellen kommen erst im Shader dazu. */
    static Canvas waterBed(long seed) {
        Ramp water = new Ramp(0x1d5a6b, 0x246b78, 0x2f7f87, 0x3f9496);
        return blotches(seed, water, 0.5, 0.5);
    }

    private static Canvas blotches(long seed, Ramp ramp, double base, double contrast) {
        ValueNoise coarse = new ValueNoise(seed, 16);
        ValueNoise fine = new ValueNoise(seed + 1, 64);
        SplitMix64 random = new SplitMix64(seed + 2);
        Canvas canvas = new Canvas(SIZE, SIZE);
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                double value = coarse.layered(x / 16f, y / 16f, 2) * 0.55 + fine.layered(x / 4f, y / 4f, 2) * 0.45;
                double grain = random.nextInt(-5, 5) / 100.0;
                canvas.set(x, y, ramp.at(Math.clamp(base + (value - 0.5) * contrast * 1.6 + grain, 0, 0.99)));
            }
        }
        return canvas;
    }

    private static void wrap(Canvas canvas, int x, int y, int rgb) {
        canvas.set(Math.floorMod(x, SIZE), Math.floorMod(y, SIZE), rgb);
    }
}
