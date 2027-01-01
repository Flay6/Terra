package terra.client.render;

import java.util.function.Consumer;

import terra.shared.core.SplitMix64;

/**
 * Partikel in der Luft, ohne Grafik und damit testbar. Alle Objekte entstehen einmal am Anfang und
 * werden wiederverwendet: Was den sichtbaren Bereich verlässt, kommt auf der anderen Seite wieder herein.
 */
final class Particles {
    enum Kind {
        POLLEN(90),
        LEAF(16),
        BUTTERFLY(6),
        FIREFLY(34);

        final int count;

        Kind(int count) {
            this.count = count;
        }
    }

    /** Ein Partikel in Weltkoordinaten. {@code brightness} läuft von 0 bis 1. */
    static final class Particle {
        final Kind kind;
        final int variant;
        final float phase;
        float x;
        float y;
        float brightness;

        private Particle(Kind kind, int variant, float phase) {
            this.kind = kind;
            this.variant = variant;
            this.phase = phase;
        }
    }

    private static final int MARGIN = 24;
    private static final int AREA_WIDTH = PixelViewport.WIDTH + 2 * MARGIN;
    private static final int AREA_HEIGHT = PixelViewport.HEIGHT + 2 * MARGIN;

    private final Particle[] all;

    Particles(long seed) {
        SplitMix64 random = new SplitMix64(seed);
        int total = 0;
        for (Kind kind : Kind.values()) {
            total += kind.count;
        }
        all = new Particle[total];
        int next = 0;
        for (Kind kind : Kind.values()) {
            for (int i = 0; i < kind.count; i++) {
                Particle particle = new Particle(kind, random.nextInt(1000), random.nextInt(6283) / 1000f);
                particle.x = random.nextInt(AREA_WIDTH);
                particle.y = random.nextInt(AREA_HEIGHT);
                all[next++] = particle;
            }
        }
    }

    /** @param darkness 0 am Tag, 1 in der Nacht: bestimmt, was gerade unterwegs ist */
    void update(CameraView camera, float time, float delta, float darkness, boolean windy) {
        float day = Math.max(0, 1 - darkness * 2);
        float night = Math.max(0, darkness * 2 - 1);
        for (Particle particle : all) {
            move(particle, time, delta, windy ? Wind.gust(particle.x, particle.y, time) : 0);
            particle.x = wrap(particle.x, camera.left() - MARGIN, AREA_WIDTH);
            particle.y = wrap(particle.y, camera.bottom() - MARGIN, AREA_HEIGHT);
            particle.brightness = switch (particle.kind) {
                case POLLEN -> day * (0.35f + 0.65f * wave(time * 0.9f + particle.phase));
                case LEAF -> 1;
                case BUTTERFLY -> day > 0.3f ? 1 : 0;
                case FIREFLY -> night * (float) Math.pow(wave(time * 1.1f + particle.phase * 3), 2.5);
            };
        }
    }

    void forEachVisible(Consumer<Particle> action) {
        for (Particle particle : all) {
            if (particle.brightness > 0.02f) {
                action.accept(particle);
            }
        }
    }

    private static void move(Particle particle, float time, float delta, float gust) {
        float phase = particle.phase;
        float speedX;
        float speedY;
        switch (particle.kind) {
            case POLLEN -> {
                speedX = 5 + 26 * gust + 4 * sin(time * 0.7f + phase);
                speedY = 3 * sin(time * 0.5f + phase * 2) - 1;
            }
            case LEAF -> {
                speedX = 14 + 62 * gust + 16 * sin(time * 1.9f + phase);
                speedY = -15 - 7 * sin(time * 1.9f + phase + 1.2f);
            }
            case BUTTERFLY -> {
                speedX = 22 * sin(time * 0.43f + phase) + 9 * sin(time * 2.3f + phase * 2);
                speedY = 15 * sin(time * 0.61f + phase * 3) + 13 * sin(time * 3.7f + phase);
            }
            case FIREFLY -> {
                speedX = 9 * sin(time * 0.53f + phase) + 4 * sin(time * 1.7f + phase * 2);
                speedY = 7 * sin(time * 0.71f + phase * 2);
            }
            default -> throw new IllegalStateException("Unbekannter Partikel: " + particle.kind);
        }
        particle.x += speedX * delta;
        particle.y += speedY * delta;
    }

    private static float wrap(float value, float start, float length) {
        float offset = (value - start) % length;
        return start + (offset < 0 ? offset + length : offset);
    }

    private static float wave(float angle) {
        return 0.5f + 0.5f * sin(angle);
    }

    private static float sin(float angle) {
        return (float) Math.sin(angle);
    }
}
