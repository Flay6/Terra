package terra.client.net;

import java.util.ArrayDeque;
import java.util.Iterator;

import terra.shared.entity.PlayerState;

/** Mischt die letzten Zustände einer fremden Figur zu einer flüssigen Bewegung. */
final class Interpolation {
    private static final int MAX_SAMPLES = 64;
    /** Weiter kann niemand zwischen zwei Updates laufen, also springt die Figur dann direkt. */
    private static final float JUMP_DISTANCE = 64;

    private record Sample(int tick, PlayerState state) {
    }

    private final ArrayDeque<Sample> samples = new ArrayDeque<>();

    /** Ticks müssen aufsteigend ankommen. */
    void add(int tick, PlayerState state) {
        if (samples.size() == MAX_SAMPLES) {
            samples.remove();
        }
        samples.add(new Sample(tick, state));
    }

    /** Die Zeit darf nur vorwärts laufen, ältere Zustände werden vergessen. Fehlt Nachschub, bleibt die Figur stehen. */
    PlayerState at(double tick) {
        while (samples.size() > 1 && second().tick() <= tick) {
            samples.remove();
        }
        Sample from = samples.element();
        if (samples.size() == 1 || tick <= from.tick()) {
            return from.state();
        }
        Sample to = second();
        PlayerState a = from.state();
        PlayerState b = to.state();
        if (Math.hypot(b.x() - a.x(), b.y() - a.y()) > JUMP_DISTANCE) {
            return a;
        }
        float mix = (float) ((tick - from.tick()) / (to.tick() - from.tick()));
        return new PlayerState(a.x() + (b.x() - a.x()) * mix, a.y() + (b.y() - a.y()) * mix, b.facing(), b.moving());
    }

    private Sample second() {
        Iterator<Sample> iterator = samples.iterator();
        iterator.next();
        return iterator.next();
    }
}
