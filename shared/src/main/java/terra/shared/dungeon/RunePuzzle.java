package terra.shared.dungeon;

import java.util.ArrayList;
import java.util.List;

import terra.shared.core.SplitMix64;

/**
 * Runensteine in einer Reihe. Wer einen berührt, schaltet ihn und seine direkten Nachbarn um. Gelöst ist das
 * Rätsel, wenn alle leuchten. Ein Bit je Stein, 1 = leuchtet. Eine Person genügt immer.
 */
public final class RunePuzzle {
    private RunePuzzle() {
    }

    /** Zustand nach dem Berühren eines Steins. */
    public static int touch(int state, int stones, int index) {
        int mask = 1 << index;
        if (index > 0) {
            mask |= 1 << index - 1;
        }
        if (index < stones - 1) {
            mask |= 1 << index + 1;
        }
        return state ^ mask;
    }

    public static boolean isSolved(int state, int stones) {
        return state == (1 << stones) - 1;
    }

    /** Anfang eines lösbaren Rätsels: vom gelösten Zustand aus rückwärts gespielt. */
    static int scrambled(int stones, SplitMix64 random) {
        while (true) {
            int state = (1 << stones) - 1;
            for (int i = 0; i < stones; i++) {
                if (random.nextInt(2) == 0) {
                    state = touch(state, stones, i);
                }
            }
            if (!isSolved(state, stones)) {
                return state;
            }
        }
    }

    /** Kürzeste Lösung als Nummern der Steine oder {@code null}, wenn es keine gibt. */
    public static List<Integer> solve(int state, int stones) {
        List<Integer> best = null;
        for (int choice = 0; choice < 1 << stones; choice++) {
            int result = state;
            List<Integer> touched = new ArrayList<>();
            for (int i = 0; i < stones; i++) {
                if ((choice >> i & 1) == 1) {
                    result = touch(result, stones, i);
                    touched.add(i);
                }
            }
            if (isSolved(result, stones) && (best == null || touched.size() < best.size())) {
                best = touched;
            }
        }
        return best;
    }
}
