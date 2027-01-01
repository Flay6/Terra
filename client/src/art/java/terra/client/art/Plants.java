package terra.client.art;

import terra.shared.core.SplitMix64;

/** Kleine Pflanzen und Dinge am Boden. Alle stehen auf dem unteren Bildrand. */
final class Plants {
    private Plants() {
    }

    static Canvas grass(int width, int height, long seed, Ramp ramp, int blades, boolean seeds) {
        SplitMix64 random = new SplitMix64(seed);
        Canvas canvas = new Canvas(width, height);
        for (int i = 0; i < blades; i++) {
            double base = width * 0.5 + (random.nextInt(-100, 100) / 100.0) * width * 0.24;
            double length = height * (0.5 + random.nextInt(48) / 100.0);
            double lean = (base - width * 0.5) * 0.9 + random.nextInt(-20, 20) / 10.0;
            int shade = random.nextInt(-1, 1);
            blade(canvas, ramp, base, height - 1, length, lean, shade);
            if (seeds && i % 2 == 0) {
                int tipX = (int) (base + lean);
                int tipY = (int) (height - length);
                for (int grain = 0; grain < 5; grain++) {
                    canvas.set(tipX + grain % 2, tipY + grain, ramp.tone(5 - grain / 2));
                }
            }
        }
        return canvas;
    }

    /** Stängel mit Blüten: Grundfarbe, helle Oberseite und Mitte. */
    static Canvas daisies(int width, int height, long seed, int petal, int shade, int center) {
        SplitMix64 random = new SplitMix64(seed);
        Canvas canvas = grass(width, height * 3 / 4, seed + 1, Ramp.GRASS, 6, false);
        Canvas result = new Canvas(width, height);
        result.draw(canvas, 0, height - canvas.height);
        int blooms = random.nextInt(3, 4);
        for (int i = 0; i < blooms; i++) {
            int x = 2 + i * (width - 5) / Math.max(1, blooms - 1) + random.nextInt(-1, 1);
            int y = random.nextInt(2, height / 2);
            stem(result, x, y, width / 2 + (x - width / 2) / 2, height - 1);
            result.fill(x - 1, y - 1, 3, 3, petal);
            result.set(x - 1, y + 1, shade);
            result.set(x + 1, y + 1, shade);
            result.set(x, y + 1, shade);
            result.set(x, y, center);
            if (i % 2 == 0) {
                result.set(x - 2, y, petal);
                result.set(x + 2, y, shade);
                result.set(x, y - 2, petal);
            }
        }
        return result;
    }

    /** Hohe Blütenkerzen. */
    static Canvas spikes(int width, int height, long seed, Ramp blossom) {
        SplitMix64 random = new SplitMix64(seed);
        Canvas result = new Canvas(width, height);
        result.draw(grass(width, height / 2, seed + 1, Ramp.GRASS, 6, false), 0, height - height / 2);
        for (int i = 0; i < 4; i++) {
            int x = 2 + i * (width - 5) / 3 + random.nextInt(0, 1);
            int top = random.nextInt(1, height / 3);
            stem(result, x, top, width / 2 + (x - width / 2) / 2, height - 1);
            int length = random.nextInt(6, 9);
            for (int j = 0; j < length; j++) {
                int half = j == 0 ? 0 : 1;
                for (int dx = -half; dx <= half; dx++) {
                    if ((j + dx) % 3 != 0 || dx == 0) {
                        result.set(x + dx, top + j, blossom.tone(4 - j / 3 - (dx > 0 ? 1 : 0)));
                    }
                }
            }
        }
        return result;
    }

    static Canvas fern(int width, int height, long seed) {
        SplitMix64 random = new SplitMix64(seed);
        Canvas canvas = new Canvas(width, height);
        for (int i = 0; i < 7; i++) {
            double angle = Math.PI * (0.1 + 0.8 * i / 6.0);
            double reach = width * 0.46;
            double rise = height * (0.45 + 0.5 * Math.sin(angle));
            for (int step = 0; step <= 16; step++) {
                double t = step / 16.0;
                int x = (int) Math.round(width / 2.0 + Math.cos(angle) * reach * t);
                int y = (int) Math.round(height - 1 - rise * (1.75 * t - 0.95 * t * t));
                int tone = (int) (1 + t * 3) + random.nextInt(2);
                canvas.set(x, y, Ramp.OAK.tone(tone));
                if (step % 2 == 0 && step > 2) {
                    int leaf = t < 0.7 ? 2 : 1;
                    for (int j = 1; j <= leaf; j++) {
                        canvas.set(x + j / 2, y - j, Ramp.OAK.tone(tone + 1));
                        canvas.set(x + j / 2, y + j, Ramp.OAK.tone(tone - 1));
                    }
                }
            }
        }
        return canvas;
    }

    static Canvas mushrooms(int width, int height, long seed) {
        SplitMix64 random = new SplitMix64(seed);
        Canvas canvas = new Canvas(width, height);
        for (int i = 0; i < 2; i++) {
            int x = 3 + i * 5;
            int y = height - 6 + i * 2 - random.nextInt(2);
            canvas.fill(x, y + 2, 2, height - y - 3, 0xe9dcc0);
            canvas.set(x + 1, y + 3, 0xb9a384);
            canvas.fill(x - 1, y, 4, 2, 0xb4402f);
            canvas.fill(x, y - 1, 2, 1, 0xd8644a);
            canvas.set(x, y, 0xf6e7c8);
            canvas.set(x + 2, y + 1, 0x7f2a2b);
        }
        canvas.outline(0x2a2024);
        return canvas;
    }

    static Canvas reeds(int width, int height, long seed) {
        SplitMix64 random = new SplitMix64(seed);
        Canvas canvas = grass(width, height, seed + 3, Ramp.GRASS, 8, false);
        for (int i = 0; i < 3; i++) {
            int x = 3 + i * (width - 7) / 2 + random.nextInt(0, 1);
            int top = random.nextInt(1, 6);
            stem(canvas, x, top, width / 2 + (x - width / 2) / 2, height - 1);
            canvas.fill(x, top + 1, 2, 6, 0x6b4430);
            canvas.fill(x, top + 1, 1, 5, 0x946343);
        }
        return canvas;
    }

    static Canvas lilyPad(int width, int height, long seed, boolean blossom) {
        Canvas canvas = new Canvas(width, height);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                double dx = (x + 0.5 - width / 2.0) / (width / 2.0 - 1);
                double dy = (y + 0.5 - height * 0.6) / (height * 0.34);
                boolean notch = dx > 0 && Math.abs(dy) < dx * 0.35;
                if (dx * dx + dy * dy < 1 && !notch) {
                    canvas.set(x, y, Ramp.LINDEN.at(0.5 - dx * 0.16 - dy * 0.2 + (seed + x) % 3 * 0.03));
                }
            }
        }
        if (blossom) {
            int x = width / 2 - 1;
            int y = height / 2 - 1;
            canvas.fill(x - 1, y, 4, 2, 0xf3c4d8);
            canvas.fill(x, y - 1, 2, 2, 0xfff0f4);
            canvas.set(x + 1, y + 1, 0xf2d060);
        }
        return canvas;
    }

    /** Herabgefallene Blätter, flach auf dem Boden. */
    static Canvas litter(int width, int height, long seed) {
        int[] colors = {0xb9772f, 0xd59a3c, 0x8f4f2c, 0x9f9440};
        SplitMix64 random = new SplitMix64(seed);
        Canvas canvas = new Canvas(width, height);
        for (int i = 0; i < 5; i++) {
            int x = random.nextInt(0, width - 3);
            int y = random.nextInt(1, height - 2);
            int color = colors[random.nextInt(colors.length)];
            canvas.set(x, y, color);
            canvas.set(x + 1, y, color);
            canvas.set(x + 1, y - 1, color);
            canvas.set(x + 2, y + 1, 0x5f3b2a);
        }
        return canvas;
    }

    static Canvas rock(int width, int height, long seed) {
        SplitMix64 random = new SplitMix64(seed);
        Canvas canvas = new Canvas(width, height);
        int facets = 7;
        double[] fx = new double[facets];
        double[] fy = new double[facets];
        double[] tilt = new double[facets];
        for (int i = 0; i < facets; i++) {
            fx[i] = random.nextInt(width);
            fy[i] = random.nextInt(height);
            tilt[i] = random.nextInt(-13, 13) / 100.0;
        }
        double phase = random.nextInt(60) / 10.0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                double dx = (x + 0.5 - width / 2.0) / (width / 2.0 - 1.5);
                double dy = (y + 0.5 - height * 0.54) / (height * 0.43);
                double angle = Math.atan2(dy, dx);
                double edge = 0.93 + 0.07 * Math.sin(angle * 3 + phase) + 0.05 * Math.sin(angle * 5 - phase);
                double distance = Math.pow(Math.pow(Math.abs(dx), 2.6) + Math.pow(Math.abs(dy), 2.6), 1 / 2.6);
                if (distance > edge) {
                    continue;
                }
                int facet = 0;
                for (int i = 1; i < facets; i++) {
                    if (Math.hypot(x - fx[i], y - fy[i]) < Math.hypot(x - fx[facet], y - fy[facet])) {
                        facet = i;
                    }
                }
                double light = 0.5 - 0.24 * dx - 0.38 * dy + tilt[facet] + random.nextInt(-4, 4) / 100.0;
                boolean moss = dy < -0.28 + 0.22 * Math.sin(x * 0.7 + phase) && random.nextInt(9) > 0;
                canvas.set(x, y, (moss ? Ramp.MOSS : Ramp.STONE).at(Math.clamp(light, 0, 0.99)));
            }
        }
        canvas.outline(0x1b2b31);
        return canvas;
    }

    static Canvas stump(int width, int height) {
        Canvas canvas = new Canvas(width, height);
        int cx = width / 2;
        for (int y = 6; y < height - 1; y++) {
            int half = 7 + (y > height - 5 ? y - height + 5 : 0);
            for (int x = cx - half; x < cx + half; x++) {
                double side = (x + 0.5 - cx) / half;
                canvas.set(x, y, Ramp.BARK.at(Math.clamp(0.5 - side * 0.38 + (x * 5 % 7 == 0 ? -0.15 : 0), 0, 0.99)));
            }
        }
        for (int y = 2; y < 11; y++) {
            for (int x = cx - 7; x < cx + 7; x++) {
                double d = Math.hypot((x + 0.5 - cx) / 7, (y + 0.5 - 6.5) / 4.2);
                if (d < 1) {
                    canvas.set(x, y, d > 0.86 ? 0x86603f : (int) (d * 7) % 2 == 0 ? 0xd9b47c : 0xbf945f);
                }
            }
        }
        canvas.fill(cx - 8, height - 6, 3, 3, Ramp.MOSS.tone(3));
        canvas.fill(cx - 7, height - 7, 2, 2, Ramp.MOSS.tone(4));
        canvas.outline(0x2a2024);
        return canvas;
    }

    static Canvas torch(int width, int height) {
        Canvas canvas = new Canvas(width, height);
        int cx = width / 2;
        for (int y = 13; y < height - 1; y++) {
            canvas.set(cx - 1, y, Ramp.BARK.tone(y % 7 == 0 ? 2 : 4));
            canvas.set(cx, y, Ramp.BARK.tone(y % 5 == 0 ? 1 : 2));
        }
        canvas.fill(cx - 3, 11, 6, 3, 0x56616a);
        canvas.fill(cx - 3, 11, 2, 2, 0x8d9aa0);
        canvas.fill(cx - 4, 10, 8, 1, 0x8d9aa0);
        canvas.fill(cx - 3, height - 4, 6, 3, Ramp.STONE.tone(2));
        canvas.fill(cx - 2, height - 4, 2, 1, Ramp.STONE.tone(4));
        canvas.outline(0x1b2228);
        return canvas;
    }

    static Canvas flame(int width, int height, int frame, int frames) {
        Canvas canvas = new Canvas(width, height);
        double turn = frame * 2 * Math.PI / frames;
        for (int y = 0; y < height; y++) {
            double t = 1 - (y + 0.5) / height;
            double center = width / 2.0 + Math.sin(turn + t * 4) * t * 1.9;
            double half = (width / 2.0 - 1) * Math.sqrt(Math.max(0, 1 - t * (1.08 + 0.12 * Math.sin(turn * 2))))
                    * (0.55 + 0.45 * Math.min(1, t * 4));
            for (int x = 0; x < width; x++) {
                double d = Math.abs(x + 0.5 - center) / Math.max(0.01, half);
                if (d < 1) {
                    double heat = d + t * 0.55;
                    canvas.set(x, y, heat < 0.5 ? 0xfff6c8 : heat < 0.82 ? 0xffd65c : heat < 1.12 ? 0xff9a2e : 0xe2541e);
                }
            }
        }
        return canvas;
    }

    private static void blade(Canvas canvas, Ramp ramp, double base, int bottom, double length, double lean, int shade) {
        int steps = (int) Math.ceil(length);
        for (int i = 0; i < steps; i++) {
            double t = i / (double) steps;
            int x = (int) Math.floor(base + lean * t * t);
            int tone = (int) Math.floor(t * 4.6) + shade;
            canvas.set(x, bottom - i, ramp.tone(tone));
            if (t < 0.3) {
                canvas.set(x + 1, bottom - i, ramp.tone(tone - 1));
            }
        }
    }

    private static void stem(Canvas canvas, int x, int top, int baseX, int bottom) {
        for (int y = top; y <= bottom; y++) {
            double t = (y - top) / (double) Math.max(1, bottom - top);
            canvas.set((int) Math.round(x + (baseX - x) * t * t), y, Ramp.GRASS.tone(t < 0.5 ? 2 : 1));
        }
    }
}
