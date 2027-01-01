package terra.client.art;

import java.util.ArrayList;
import java.util.List;

import terra.client.art.Foliage.Lobe;
import terra.shared.core.SplitMix64;

/** Bäume und Büsche, Stamm unten in der Mitte. */
final class Trees {
    private Trees() {
    }

    /** Laubbaum mit runder, voller Krone. */
    static Canvas broadleaf(int width, int height, long seed, Ramp leaves, Ramp bark) {
        SplitMix64 random = new SplitMix64(seed);
        Canvas canvas = new Canvas(width, height);
        double crownHeight = height * 0.72;
        double centerX = width / 2.0;
        int trunkWidth = Math.max(5, bark == Ramp.BIRCH ? 5 : width / 9);
        trunk(canvas, random, (int) centerX, (int) (crownHeight * 0.62), trunkWidth, bark);
        branch(canvas, bark, centerX - 1, crownHeight * 0.98, -width * 0.2, -height * 0.13);
        branch(canvas, bark, centerX + 1, crownHeight * 0.94, width * 0.19, -height * 0.12);
        List<Lobe> lobes = new ArrayList<>();
        double rx = width * 0.5 - 3;
        double ry = crownHeight * 0.5 - 2;
        lobes.add(new Lobe(centerX + random.nextInt(-5, 5), ry * 0.66 + 2, rx * 0.74, ry * 0.64));
        int ring = 5;
        for (int i = 0; i < ring; i++) {
            double angle = Math.PI * (0.02 + i / (double) (ring - 1) * 0.96);
            double size = 0.42 + random.nextInt(12) / 100.0;
            double x = centerX + Math.cos(angle) * rx * (0.98 - size);
            double y = ry * 1.08 + Math.sin(angle) * ry * (0.9 - size) + random.nextInt(-2, 2);
            lobes.add(new Lobe(x, y, rx * size, ry * size * 0.95));
        }
        lobes.add(new Lobe(centerX + random.nextInt(-4, 4), ry, rx * 0.66, ry * 0.68));
        Foliage foliage = new Foliage(width, height, random);
        foliage.grow(lobes, Math.max(5.8, width / 11.5));
        Canvas crown = new Canvas(width, height);
        foliage.paint(crown, leaves);
        shadeUnder(canvas, crown, bark);
        crown.outline(Ramp.OUTLINE);
        canvas.outline(0x1f1a1f);
        canvas.draw(crown, 0, 0);
        return canvas;
    }

    /** Nadelbaum aus übereinanderliegenden Zweigreihen, die oberen liegen vorne. */
    static Canvas conifer(int width, int height, long seed, Ramp needles) {
        SplitMix64 random = new SplitMix64(seed);
        Canvas canvas = new Canvas(width, height);
        int centerX = width / 2;
        trunk(canvas, random, centerX, height * 2 / 3, 6, Ramp.BARK);
        canvas.outline(0x1f1a1f);
        Canvas crown = new Canvas(width, height);
        int tiers = 7;
        double crownBottom = height * 0.87;
        for (int tier = tiers - 1; tier >= 0; tier--) {
            double share = (tier + 1) / (double) tiers;
            double bottom = 14 + (crownBottom - 14) * Math.pow(share, 0.95);
            double top = tier == 0 ? 2 : bottom - crownBottom / tiers * 1.9;
            double half = (width / 2.0 - 3) * Math.pow(share, 0.8) * (0.93 + random.nextInt(14) / 100.0);
            needleTier(crown, random, needles, centerX, top, bottom, half);
        }
        crown.outline(Ramp.OUTLINE);
        canvas.draw(crown, 0, 0);
        return canvas;
    }

    static Canvas bush(int width, int height, long seed, Ramp leaves, int blossom) {
        SplitMix64 random = new SplitMix64(seed);
        List<Lobe> lobes = List.of(
                new Lobe(width * 0.30, height * 0.60, width * 0.27, height * 0.34),
                new Lobe(width * 0.70, height * 0.62, width * 0.27, height * 0.32),
                new Lobe(width * 0.50, height * 0.46, width * 0.32, height * 0.40));
        Foliage foliage = new Foliage(width, height, random);
        foliage.grow(lobes, 4.6);
        Canvas canvas = new Canvas(width, height);
        foliage.paint(canvas, leaves);
        for (int i = 0; blossom != 0 && i < 70; i++) {
            int x = random.nextInt(3, width - 5);
            int y = random.nextInt(3, height * 3 / 4);
            if (canvas.filled(x, y) && canvas.filled(x + 1, y + 1) && i % 4 == 0) {
                canvas.fill(x, y, 2, 2, blossom);
                canvas.set(x, y, lighten(blossom));
            }
        }
        canvas.outline(Ramp.OUTLINE);
        return canvas;
    }

    private static int lighten(int rgb) {
        int red = Math.min(255, (rgb >> 16 & 255) + 45);
        int green = Math.min(255, (rgb >> 8 & 255) + 45);
        int blue = Math.min(255, (rgb & 255) + 45);
        return red << 16 | green << 8 | blue;
    }

    /** Stamm mit Rinde und ausgestellten Wurzeln, Licht von links. */
    private static void trunk(Canvas canvas, SplitMix64 random, int centerX, int top, int width, Ramp bark) {
        int bottom = canvas.height - 3;
        int[] groove = new int[canvas.width];
        for (int i = 0; i < groove.length; i++) {
            groove[i] = random.nextInt(3) - 1;
        }
        for (int y = top; y <= bottom; y++) {
            double flare = Math.max(0, 1 - (bottom - y) / 9.0);
            double half = width / 2.0 + flare * flare * width * 0.55;
            double lean = Math.sin(y * 0.11) * 0.8;
            for (int x = (int) Math.floor(centerX + lean - half); x < centerX + lean + half; x++) {
                double side = (x + 0.5 - centerX - lean) / half;
                double light = 0.56 - 0.42 * side - 0.12 * Math.abs(side) + groove[x] * 0.1;
                if (bark == Ramp.BIRCH) {
                    boolean mark = Math.floorMod(y * 7 + groove[y % groove.length] * 5, 23) < 3 && side < 0.3;
                    canvas.set(x, y, mark ? 0x3a3d3d : bark.at(Math.clamp(light + 0.12, 0, 0.99)));
                } else {
                    boolean crack = (y + groove[x] * 4 + x * 3) % 9 == 0;
                    canvas.set(x, y, bark.at(Math.clamp(light - (crack ? 0.18 : 0), 0, 0.99)));
                }
            }
        }
        for (int root = -1; root <= 1; root += 2) {
            int x = centerX + root * (width / 2 + 3);
            canvas.fill(Math.min(x, x + root * 2), bottom, 3, 1, bark.tone(root < 0 ? 3 : 1));
        }
    }

    private static void branch(Canvas canvas, Ramp bark, double x, double y, double dx, double dy) {
        int steps = (int) Math.hypot(dx, dy);
        for (int i = 0; i <= steps; i++) {
            double t = i / (double) steps;
            int thickness = t < 0.5 ? 3 : 2;
            canvas.fill((int) (x + dx * t), (int) (y + dy * t), thickness, thickness, bark.tone(dx < 0 ? 2 : 1));
        }
    }

    /** Der Stamm liegt direkt unter der Krone in ihrem Schatten. */
    private static void shadeUnder(Canvas trunk, Canvas crown, Ramp bark) {
        for (int x = 0; x < trunk.width; x++) {
            int lowest = -1;
            for (int y = 0; y < crown.height; y++) {
                lowest = crown.filled(x, y) ? y : lowest;
            }
            for (int y = Math.max(0, lowest); lowest >= 0 && y < Math.min(trunk.height, lowest + 7); y++) {
                if (trunk.filled(x, y)) {
                    trunk.set(x, y, bark.tone(y < lowest + 4 ? 0 : 1));
                }
            }
        }
    }

    private static void needleTier(Canvas canvas, SplitMix64 random, Ramp ramp, int centerX,
                                   double top, double bottom, double half) {
        int phase = random.nextInt(7);
        for (int x = (int) (centerX - half); x <= centerX + half; x++) {
            double side = (x + 0.5 - centerX) / half;
            double upper = top + (bottom - top) * Math.pow(Math.abs(side), 1.25) * 0.86;
            int tooth = Math.abs(Math.floorMod(x + phase, 7) - 3);
            double lower = bottom - 3 - Math.abs(side) * 1.5 + (3 - tooth) * 1.6 + random.nextInt(2);
            for (int y = (int) upper; y <= lower; y++) {
                double depth = (y - upper) / Math.max(1, lower - upper);
                double light = 0.66 - 0.5 * depth - 0.24 * side + (3 - tooth) * 0.035 + random.nextInt(-9, 9) / 100.0;
                canvas.set(x, y, ramp.at(Math.clamp(light, 0, 0.99)));
            }
        }
    }
}
