package terra.client.net;

import java.util.ArrayDeque;
import java.util.Iterator;

import terra.shared.entity.Interpolated;

/** Mischt die letzten Zustände einer fremden Figur zu einer flüssigen Bewegung. */
final class Interpolation<T extends Interpolated<T>> {
    private static final int MAX_SAMPLES = 64;
    /** Weiter kann niemand zwischen zwei Updates laufen, also springt die Figur dann direkt. */
    private static final float JUMP_DISTANCE = 64;

    private record Sample<T>(int tick, T state) {
    }

    private final ArrayDeque<Sample<T>> samples = new ArrayDeque<>();

    /** Ticks müssen aufsteigend ankommen. */
    void add(int tick, T state) {
        if (samples.size() == MAX_SAMPLES) {
            samples.remove();
        }
        samples.add(new Sample<>(tick, state));
    }

    /** Die Zeit darf nur vorwärts laufen, ältere Zustände werden vergessen. Fehlt Nachschub, bleibt die Figur stehen. */
    T at(double tick) {
        while (samples.size() > 1 && second().tick() <= tick) {
            samples.remove();
        }
        Sample<T> from = samples.element();
        if (samples.size() == 1 || tick <= from.tick()) {
            return from.state();
        }
        Sample<T> to = second();
        T a = from.state();
        T b = to.state();
        if (Math.hypot(b.x() - a.x(), b.y() - a.y()) > JUMP_DISTANCE) {
            return a;
        }
        float mix = (float) ((tick - from.tick()) / (to.tick() - from.tick()));
        return a.towards(b, mix);
    }

    private Sample<T> second() {
        Iterator<Sample<T>> iterator = samples.iterator();
        iterator.next();
        return iterator.next();
    }
}
