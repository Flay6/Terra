package terra.client.art;

import terra.client.render.ValueNoise;
import terra.shared.core.SplitMix64;

/** Bilder der Weltkarte. Die Biome stehen immer in derselben Reihenfolge: Wald, Höhle, Wüste, Eis, Vulkan, Schatten. */
final class Maps {
    private static final Ramp[] LAND = {
        new Ramp(0x2f5f3d, 0x3a703f, 0x488243, 0x5b9447, 0x74a64e),
        new Ramp(0x2f3644, 0x3a4252, 0x475061, 0x566070, 0x687280),
        new Ramp(0xa67c48, 0xb98f54, 0xcaa263, 0xd9b475, 0xe6c68a),
        new Ramp(0x8fb4cb, 0xa5c6d8, 0xbad6e3, 0xcfe4ec, 0xe4f1f5),
        new Ramp(0x35262a, 0x432e30, 0x523837, 0x63443f, 0x765248),
        new Ramp(0x2c2440, 0x372c50, 0x443661, 0x524273, 0x635187)};
    private static final Ramp SAND_ROCK = new Ramp(0x6f4a34, 0x93643f, 0xb5834f, 0xd3a566, 0xeac78a);
    private static final Ramp ICE = new Ramp(0x3d7fae, 0x62a8d0, 0x95cfe8, 0xc6ebf6, 0xf4fdff);
    private static final Ramp LAVA_ROCK = new Ramp(0x1f1618, 0x33242a, 0x4a3438, 0x634748, 0x80605a);
    private static final Ramp LAVA = new Ramp(0xb8321a, 0xf06a1f, 0xffb43c, 0xfff0a0);
    private static final Ramp SHADE = new Ramp(0x191430, 0x2a2048, 0x41316b, 0x64499c, 0x9a74d6);
    private static final Ramp CAVE_ROCK = new Ramp(0x1f2530, 0x323b49, 0x4b5665, 0x6a7685, 0x909ba6);
    private static final Ramp CACTUS = new Ramp(0x1f5240, 0x2f7048, 0x4b9250, 0x7ab55c);
    private static final Ramp GOLD = new Ramp(0x8a5a1e, 0xc98f2e, 0xf2c14a, 0xffe9a0);

    /** Normal, Elite, Schatz, Händler, Boss. */
    private static final Ramp[] TYPES = {
        new Ramp(0x1f4a6b, 0x2f6c94, 0x4b93bb, 0x8cc7e0),
        new Ramp(0x6b1f22, 0x9c2f2c, 0xc94a38, 0xf08a62),
        new Ramp(0x7a4a14, 0xb3751f, 0xe0a530, 0xffdb70),
        new Ramp(0x17503f, 0x217556, 0x38a070, 0x80d49a),
        new Ramp(0x41206b, 0x623097, 0x8a4cc4, 0xc291ee)};
    private static final Ramp LOCKED = new Ramp(0x2b3238, 0x3d464d, 0x545e65, 0x707a80);
    private static final int LIGHT = 0xfff6dc;
    private static final int LOCKED_LIGHT = 0x9aa3a6;

    private static final String[][] SIGNS = {
        {
            "#.........#",
            "##.......##",
            ".##.....##.",
            "..##...##..",
            "...##.##...",
            "....###....",
            "#..##.##..#",
            ".###...###.",
            "..#.....#..",
            ".#.#...#.#."},
        {
            "..#######..",
            ".#########.",
            ".#########.",
            ".#..###..#.",
            ".#..###..#.",
            ".####.####.",
            "..#######..",
            "...#.#.#...",
            "...#.#.#..."},
        {
            "..#######..",
            ".#########.",
            "###########",
            "####...####",
            "...........",
            "####.#.####",
            "####...####",
            "###########",
            "###########"},
        {
            "...#####...",
            "....###....",
            "...........",
            "....###....",
            "..#######..",
            ".####..###.",
            ".###.#####.",
            ".####..###.",
            ".#####.###.",
            ".###..####.",
            "..#######.."},
        {
            "#....#....#",
            "##..###..##",
            "###.###.###",
            "###########",
            "###########",
            ".#########.",
            "...........",
            ".#########."}};

    private Maps() {
    }

    /** Nahtlose Landschaft eines Bioms von oben. */
    static Canvas terrain(int size, int biome) {
        ValueNoise coarse = new ValueNoise(900 + biome, size / 32);
        ValueNoise fine = new ValueNoise(950 + biome, size / 8);
        SplitMix64 random = new SplitMix64(970 + biome);
        Canvas canvas = new Canvas(size, size);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                double value = coarse.layered(x / 32f, y / 32f, 2) * 0.65 + fine.layered(x / 8f, y / 8f, 1) * 0.35;
                // Dünen: In der Wüste liegen die Flecken als lange Wellen quer.
                if (biome == 2) {
                    value = value * 0.6 + 0.2 + 0.2 * Math.sin((y + value * 26) * 2 * Math.PI / 16);
                }
                canvas.set(x, y, LAND[biome].at(Math.clamp(0.5 + (value - 0.5) * 1.25 + random.nextInt(-3, 3) / 100.0,
                        0, 0.99)));
            }
        }
        for (int i = 0; i < size; i++) {
            int x = random.nextInt(size);
            int y = random.nextInt(size);
            int length = random.nextInt(1, 3);
            int tone = LAND[biome].tone(i % 2 == 0 ? 4 : 0);
            for (int j = 0; j < length; j++) {
                canvas.set(Math.floorMod(x + (biome == 0 ? 0 : j), size),
                        Math.floorMod(y - (biome == 0 ? j : 0), size), tone);
            }
        }
        return canvas;
    }

    /** Ausgefranster linker Rand eines Bioms, der über das vorige ragt. Passt rechts an {@link #terrain}. */
    static Canvas edge(int width, int height, int biome) {
        Canvas land = terrain(height, biome);
        Canvas canvas = new Canvas(width, height);
        ValueNoise coast = new ValueNoise(990 + biome, height / 16);
        ValueNoise islands = new ValueNoise(995 + biome, height / 4);
        for (int y = 0; y < height; y++) {
            double border = coast.layered(0.5f, y / 16f, 2) * width * 1.1 - 2;
            for (int x = 0; x < width; x++) {
                double spray = (islands.at(x / 4f, y / 4f) - 0.5) * 14;
                if (x + spray >= border) {
                    canvas.set(x, y, land.get(height - width + x, y));
                }
            }
        }
        return canvas;
    }

    /** Kleine Dinge in der Landschaft, je Biom vier. */
    static Canvas decor(int size, int variant, int biome) {
        Canvas canvas = new Canvas(size, size);
        switch (biome) {
            case 0 -> {
                if (variant == 3) {
                    crown(canvas, 9, 14, 6, Ramp.LINDEN);
                } else if (variant == 2) {
                    conifer(canvas, 11, 20, Ramp.PINE);
                } else {
                    crown(canvas, 12, 10, 7, variant == 0 ? Ramp.OAK : Ramp.OAK_WARM);
                    crown(canvas, 6, 14, 5, Ramp.OAK);
                }
            }
            case 1 -> {
                peak(canvas, 12, variant == 0 ? 17 : 12, 9, CAVE_ROCK, -1);
                if (variant >= 2) {
                    crystal(canvas, 6, 21, 7, new Ramp(0x2b6f8f, 0x49b3c9, 0x9fecee, 0xffffff));
                    crystal(canvas, 11, 21, 4, new Ramp(0x2b6f8f, 0x49b3c9, 0x9fecee, 0xffffff));
                }
            }
            case 2 -> {
                if (variant == 0 || variant == 3) {
                    cactus(canvas, 11, 21, variant == 0 ? 13 : 9);
                } else {
                    peak(canvas, 12, variant == 1 ? 10 : 6, variant == 1 ? 10 : 7, SAND_ROCK, -1);
                }
            }
            case 3 -> {
                if (variant == 0) {
                    conifer(canvas, 11, 20, new Ramp(0x2f6070, 0x4b8795, 0x86b8c4, 0xc8e6ec, 0xffffff));
                } else if (variant == 3) {
                    crystal(canvas, 8, 21, 11, ICE);
                    crystal(canvas, 14, 21, 7, ICE);
                } else {
                    peak(canvas, 12, variant == 1 ? 17 : 11, 10, new Ramp(0x4a6a82, 0x6d8ea3, 0x94b2c2, 0xbdd2dc), 0xffffff);
                }
            }
            case 4 -> {
                if (variant == 0) {
                    volcano(canvas);
                } else if (variant == 1) {
                    pool(canvas, 12, 17, 9, 4);
                } else {
                    peak(canvas, 12, variant == 2 ? 11 : 7, 8, LAVA_ROCK, -1);
                }
            }
            default -> {
                if (variant == 0) {
                    deadTree(canvas, 11, 21);
                } else if (variant == 1) {
                    crystal(canvas, 8, 21, 12, SHADE);
                    crystal(canvas, 14, 21, 7, SHADE);
                } else {
                    peak(canvas, 12, variant == 2 ? 15 : 8, 8, SHADE, -1);
                }
            }
        }
        canvas.outline(biome == 2 ? 0x4a3026 : biome == 3 ? 0x35546b : Ramp.OUTLINE);
        return canvas;
    }

    /** Münze mit dem Zeichen der Knotenart. Zeilen: offen, geschafft, gesperrt. */
    static Canvas node(int size, int type, int state) {
        Canvas canvas = new Canvas(size, size);
        Ramp color = state == 2 ? LOCKED : TYPES[type];
        Ramp ring = state == 2 ? LOCKED : state == 1 ? GOLD : Ramp.STONE;
        double center = (size - 1) / 2.0;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                double distance = Math.hypot(x - center, y - center);
                double light = 0.55 - (x - center + y - center) / size * 0.7;
                if (distance < center - 2.2) {
                    canvas.set(x, y, color.at(Math.clamp(light, 0, 0.99)));
                } else if (distance < center - 0.4) {
                    canvas.set(x, y, ring.at(Math.clamp(light + 0.12, 0, 0.99)));
                }
            }
        }
        String[] sign = SIGNS[type];
        int top = (size - sign.length) / 2;
        int left = (size - sign[0].length() + 1) / 2;
        for (int pass = 0; pass < 2; pass++) {
            for (int y = 0; y < sign.length; y++) {
                for (int x = 0; x < sign[y].length(); x++) {
                    if (sign[y].charAt(x) == '#') {
                        canvas.set(left + x, top + y + 1 - pass,
                                pass == 0 ? color.tone(0) : state == 2 ? LOCKED_LIGHT : LIGHT);
                    }
                }
            }
        }
        if (state == 1) {
            check(canvas, size - 9, size - 9);
        }
        canvas.outline(Ramp.OUTLINE);
        return canvas;
    }

    /** Für kleine Maßstäbe: nur Farbe und Form, Boss und Schatz eckig. */
    static Canvas smallNode(int size, int type, int state) {
        Canvas canvas = new Canvas(size, size);
        Ramp color = state == 2 ? LOCKED : TYPES[type];
        double center = (size - 1) / 2.0;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                double dx = Math.abs(x - center);
                double dy = Math.abs(y - center);
                double distance = switch (type) {
                    case 1, 4 -> (dx + dy) * 0.78;
                    case 2 -> Math.max(dx, dy) * 1.12;
                    default -> Math.hypot(dx, dy);
                };
                if (distance < center - 0.6) {
                    boolean ring = state == 1 && distance > center - 2;
                    double light = 0.7 - (x - center + y - center) / size * 0.7;
                    canvas.set(x, y, ring ? GOLD.tone(2) : color.at(Math.clamp(light, 0, 0.99)));
                }
            }
        }
        canvas.outline(Ramp.OUTLINE);
        return canvas;
    }

    /** Die Heimatbasis am Anfang aller Wege. */
    static Canvas base(int width, int height) {
        Canvas canvas = new Canvas(width, height);
        Ramp wall = new Ramp(0x8a6a48, 0xb08d5e, 0xd2b27c, 0xecd6a4);
        Ramp roof = new Ramp(0x6b2a24, 0x95392c, 0xbf5236, 0xe28050);
        house(canvas, 16, 26, 7, wall, roof);
        house(canvas, 8, 27, 5, wall, new Ramp(0x2b4a6b, 0x3b6a94, 0x5b91ba, 0x95c0dc));
        canvas.fill(26, 3, 1, 12, Ramp.BARK.tone(3));
        canvas.fill(27, 3, 4, 4, GOLD.tone(2));
        canvas.fill(27, 6, 4, 1, GOLD.tone(1));
        canvas.outline(Ramp.OUTLINE);
        return canvas;
    }

    /** Vier Ecken um den gewählten Knoten. */
    static Canvas selection(int size) {
        Canvas canvas = new Canvas(size, size);
        int end = size - 2;
        for (int i = 0; i < 7; i++) {
            for (int thickness = 0; thickness < 2; thickness++) {
                int color = thickness == 0 ? GOLD.tone(3) : GOLD.tone(2);
                int near = 1 + thickness;
                int far = end - thickness;
                canvas.set(1 + i, near, color);
                canvas.set(end - i, near, color);
                canvas.set(1 + i, far, color);
                canvas.set(end - i, far, color);
                canvas.set(near, 1 + i, color);
                canvas.set(near, end - i, color);
                canvas.set(far, 1 + i, color);
                canvas.set(far, end - i, color);
            }
        }
        canvas.outline(Ramp.OUTLINE);
        return canvas;
    }

    /** Zeiger eines Spielers. Hell gezeichnet, das Spiel färbt ihn in der Farbe des Spielers. */
    static Canvas ping(int width, int height) {
        Canvas canvas = new Canvas(width, height);
        double center = (width - 1) / 2.0;
        for (int y = 1; y < height - 1; y++) {
            double half = y < center ? Math.sqrt(Math.max(0, (center - 1) * (center - 1) - (y - center) * (y - center)))
                    : (center - 1) * (height - 1.5 - y) / (height - 1.5 - center);
            for (int x = (int) Math.ceil(center - half); x <= center + half; x++) {
                canvas.set(x, y, x < center ? 0xffffff : 0xd4d4d4);
            }
        }
        canvas.fill((int) center - 1, (int) center - 2, 3, 4, 0x303030);
        canvas.outline(Ramp.OUTLINE);
        return canvas;
    }

    /** Fahne über dem Knoten, in dem die Gruppe gerade ist. */
    static Canvas flag(int width, int height) {
        Canvas canvas = new Canvas(width, height);
        canvas.fill(2, 1, 1, height - 2, Ramp.BARK.tone(4));
        for (int x = 3; x < width - 1; x++) {
            int wave = (x / 3) % 2;
            canvas.fill(x, 2 + wave, 1, 6, x < width / 2 ? 0xf58468 : 0xdb4d42);
        }
        canvas.outline(Ramp.OUTLINE);
        return canvas;
    }

    private static void check(Canvas canvas, int left, int top) {
        canvas.fill(left, top, 8, 8, Ramp.OUTLINE);
        for (int i = 0; i < 2; i++) {
            canvas.fill(left + 1 + i, top + 4 + i, 1, 2, 0x8ef07a);
        }
        for (int i = 0; i < 4; i++) {
            canvas.fill(left + 3 + i, top + 5 - i, 1, 2, 0x8ef07a);
        }
    }

    private static void crown(Canvas canvas, int cx, int cy, int radius, Ramp ramp) {
        canvas.fill(cx - 1, cy + radius - 2, 2, 5, Ramp.BARK.tone(2));
        for (int y = -radius; y <= radius; y++) {
            for (int x = -radius; x <= radius; x++) {
                double bumps = Math.sin(x * 1.7 + y * 2.3) * 0.7;
                if (Math.hypot(x, y * 1.12) + bumps < radius) {
                    double light = 0.5 - (x + y * 1.5) / (radius * 4.2) + bumps * 0.12;
                    canvas.set(cx + x, cy + y, ramp.at(Math.clamp(light, 0, 0.99)));
                }
            }
        }
    }

    private static void conifer(Canvas canvas, int cx, int bottom, Ramp ramp) {
        canvas.fill(cx, bottom - 2, 2, 3, Ramp.BARK.tone(2));
        for (int y = 2; y < bottom - 1; y++) {
            int half = (y - 1) % 6 / 2 + y / 4;
            for (int x = -half; x <= half + 1; x++) {
                canvas.set(cx + x, y, ramp.at(Math.clamp(0.62 - x * 0.07 - (y - 1) % 6 * 0.05, 0, 0.99)));
            }
        }
    }

    /** Fels mit heller linker und dunkler rechter Seite, wahlweise mit Schnee. */
    private static void peak(Canvas canvas, int cx, int height, int half, Ramp ramp, int snow) {
        int top = 21 - height;
        for (int y = top; y <= 21; y++) {
            double width = half * Math.pow((y - top + 1.0) / (height + 1), 0.8);
            int ridge = cx + (y - top) % 4 / 2 - 1;
            for (int x = (int) Math.round(cx - width); x <= Math.round(cx + width); x++) {
                double light = x < ridge ? 0.82 - (ridge - x) * 0.03 : 0.38 - (x - ridge) * 0.03;
                boolean capped = snow >= 0 && y - top < height / 3 + (x * 5 + 1) % 3;
                canvas.set(x, y, capped ? x < ridge ? snow : 0xcfe0ec : ramp.at(Math.clamp(light, 0, 0.99)));
            }
        }
    }

    private static void crystal(Canvas canvas, int cx, int bottom, int height, Ramp ramp) {
        int half = Math.max(1, height / 4);
        for (int y = 0; y < height; y++) {
            int width = Math.min(half, y);
            for (int x = -width; x <= width; x++) {
                canvas.set(cx + x, bottom - height + 1 + y, ramp.at(x < 0 ? 0.9 : x == 0 ? 0.65 : 0.3));
            }
        }
    }

    private static void cactus(Canvas canvas, int cx, int bottom, int height) {
        canvas.fill(cx, bottom - height, 3, height, CACTUS.tone(1));
        canvas.fill(cx, bottom - height, 1, height, CACTUS.tone(3));
        int arm = bottom - height / 2;
        canvas.fill(cx - 4, arm, 4, 2, CACTUS.tone(2));
        canvas.fill(cx - 4, arm - 4, 2, 5, CACTUS.tone(2));
        canvas.fill(cx + 3, arm - 2, 4, 2, CACTUS.tone(1));
        canvas.fill(cx + 5, arm - 6, 2, 5, CACTUS.tone(1));
    }

    private static void volcano(Canvas canvas) {
        peak(canvas, 12, 15, 10, LAVA_ROCK, -1);
        canvas.fill(10, 7, 5, 2, LAVA.tone(2));
        for (int y = 8; y < 19; y++) {
            int x = 12 + (int) Math.round(Math.sin(y * 0.9) * 1.4);
            canvas.set(x, y, LAVA.tone(y < 12 ? 2 : 1));
            canvas.set(x + 1, y, LAVA.tone(0));
        }
    }

    private static void pool(Canvas canvas, int cx, int cy, int halfWidth, int halfHeight) {
        for (int y = -halfHeight; y <= halfHeight; y++) {
            for (int x = -halfWidth; x <= halfWidth; x++) {
                double distance = Math.hypot((double) x / halfWidth, (double) y / halfHeight);
                if (distance <= 1) {
                    canvas.set(cx + x, cy + y, LAVA.at(Math.clamp(0.95 - distance * 0.9, 0, 0.99)));
                }
            }
        }
    }

    private static void deadTree(Canvas canvas, int cx, int bottom) {
        canvas.fill(cx, 8, 2, bottom - 7, SHADE.tone(1));
        canvas.fill(cx, 8, 1, bottom - 7, SHADE.tone(2));
        for (int i = 0; i < 6; i++) {
            canvas.fill(cx - 1 - i, 12 - i, 1, 2, SHADE.tone(2));
            canvas.fill(cx + 2 + i, 10 - i, 1, 2, SHADE.tone(1));
            if (i < 4) {
                canvas.fill(cx + 2 + i, 15 - i, 1, 2, SHADE.tone(1));
            }
        }
    }

    private static void house(Canvas canvas, int cx, int bottom, int half, Ramp wall, Ramp roof) {
        int wallTop = bottom - half;
        for (int y = wallTop; y <= bottom; y++) {
            for (int x = cx - half + 1; x < cx + half; x++) {
                canvas.set(x, y, wall.tone(x < cx ? 3 : 1));
            }
        }
        for (int i = 0; i <= half + 1; i++) {
            for (int x = cx - i; x <= cx + i; x++) {
                canvas.set(x, wallTop - half - 1 + i, roof.tone(x < cx ? 3 - i % 2 : 1));
            }
        }
        canvas.fill(cx - 1, bottom - 3, 3, 4, Ramp.BARK.tone(1));
        canvas.fill(cx - half + 2, wallTop + 2, 2, 2, GOLD.tone(3));
    }
}
