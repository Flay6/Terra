package terra.client.art;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import terra.shared.core.SplitMix64;

/**
 * Laub aus vielen Blattbüscheln. Jedes Büschel ist oben links hell und unten dunkel, dazu kommt die
 * Rundung des ganzen Astbereichs. So entsteht Tiefe ohne sichtbare Kreise.
 */
final class Foliage {
    /** Ellipse, die ein Teil der Krone ausfüllt. */
    record Lobe(double x, double y, double radiusX, double radiusY) {
        /** 0 in der Mitte, 1 am Rand. */
        double distance(double px, double py) {
            return Math.hypot((px - x) / radiusX, (py - y) / radiusY);
        }
    }

    private record Clump(double x, double y, double radius, double light, double phase) {
    }

    private static final double EMPTY = -1;
    private static final int[][][] LEAVES = {
        {{0, 0}, {1, 0}, {2, 1}},
        {{0, 0}, {-1, 0}, {-2, 1}},
        {{0, 0}, {1, 0}, {0, 1}},
        {{0, 0}, {1, -1}},
        {{0, 0}, {-1, 1}, {-1, 0}},
    };

    private final int width;
    private final int height;
    private final SplitMix64 random;
    private final double[] light;

    Foliage(int width, int height, SplitMix64 random) {
        this.width = width;
        this.height = height;
        this.random = random;
        this.light = new double[width * height];
        java.util.Arrays.fill(light, EMPTY);
    }

    void grow(List<Lobe> lobes, double clumpRadius) {
        double top = lobes.stream().mapToDouble(lobe -> lobe.y - lobe.radiusY).min().orElseThrow();
        double bottom = lobes.stream().mapToDouble(lobe -> lobe.y + lobe.radiusY).max().orElseThrow();
        double left = lobes.stream().mapToDouble(lobe -> lobe.x - lobe.radiusX).min().orElseThrow();
        double right = lobes.stream().mapToDouble(lobe -> lobe.x + lobe.radiusX).max().orElseThrow();
        List<Clump> clumps = new ArrayList<>();
        for (int attempt = 0; attempt < 6000; attempt++) {
            double x = left + unit() * (right - left);
            double y = top + unit() * (bottom - top);
            double radius = clumpRadius * (0.75 + unit() * 0.5);
            Lobe lobe = nearest(lobes, x, y);
            if (lobe.distance(x, y) > 1 - radius * 0.5 / Math.min(lobe.radiusX, lobe.radiusY)
                    || clumps.stream().anyMatch(c -> Math.hypot(c.x - x, (c.y - y) * 1.25) < clumpRadius * 0.98)) {
                continue;
            }
            double lobeLight = -0.55 * (x - lobe.x) / lobe.radiusX - 0.85 * (y - lobe.y) / lobe.radiusY;
            double crownLight = -0.5 * (2 * (x - left) / (right - left) - 1) - (2 * (y - top) / (bottom - top) - 1);
            clumps.add(new Clump(x, y, radius, 0.45 + 0.10 * lobeLight + 0.15 * crownLight, unit() * 6.3));
        }
        clumps.sort(Comparator.comparingDouble(Clump::y));
        clumps.forEach(this::drawClump);
        int leaves = (int) ((right - left) * (bottom - top) / 15);
        for (int i = 0; i < leaves; i++) {
            drawLeaf((int) (left + unit() * (right - left)), (int) (top + unit() * (bottom - top)));
        }
    }

    void paint(Canvas canvas, Ramp ramp) {
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (light[y * width + x] != EMPTY) {
                    canvas.set(x, y, ramp.at(light[y * width + x]));
                }
            }
        }
    }

    private void drawClump(Clump clump) {
        int reach = (int) Math.ceil(clump.radius * 1.4);
        for (int y = (int) clump.y - reach; y <= clump.y + reach; y++) {
            for (int x = (int) clump.x - reach; x <= clump.x + reach; x++) {
                double dx = (x + 0.5 - clump.x) / clump.radius;
                double dy = (y + 0.5 - clump.y) / clump.radius * 1.15;
                double angle = Math.atan2(dy, dx);
                double edge = 1 + 0.13 * Math.sin(angle * 5 + clump.phase) + 0.11 * Math.sin(angle * 9 - clump.phase * 2);
                double distance = Math.hypot(dx, dy) / edge;
                if (distance > 1 || x < 0 || y < 0 || x >= width || y >= height) {
                    continue;
                }
                double local = -0.17 * dx - 0.33 * dy;
                double rim = distance > 0.72 && dy > 0 ? -0.2 : 0;
                light[y * width + x] = Math.clamp(clump.light + local + rim, 0, 0.999);
            }
        }
    }

    /** Helle Blätter auf der Lichtseite, dunkle auf der Schattenseite; am Rand stehen sie leicht über. */
    private void drawLeaf(int x, int y) {
        int[][] shape = LEAVES[random.nextInt(LEAVES.length)];
        double here = x < 0 || y < 0 || x >= width || y >= height ? EMPTY : light[y * width + x];
        if (here == EMPTY) {
            return;
        }
        double change = unit() < 0.25 + here * 0.75 ? 0.145 : -0.145;
        for (int[] point : shape) {
            int px = x + point[0];
            int py = y + point[1];
            if (px >= 1 && py >= 1 && px < width - 1 && py < height - 1) {
                light[py * width + px] = Math.clamp(here + change, 0, 0.999);
            }
        }
    }

    private static Lobe nearest(List<Lobe> lobes, double x, double y) {
        return lobes.stream().min(Comparator.comparingDouble(lobe -> lobe.distance(x, y))).orElseThrow();
    }

    private double unit() {
        return random.nextInt(1 << 20) / (double) (1 << 20);
    }
}
