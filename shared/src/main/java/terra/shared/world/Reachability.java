package terra.shared.world;

import java.util.ArrayDeque;
import java.util.function.IntPredicate;

/** Flutfüllung über die vier direkten Nachbarn. */
public final class Reachability {
    private Reachability() {
    }

    /**
     * @param solid blockiert das Tile mit Index {@code y * width + x}?
     * @return je Tile, ob es vom Start aus begehbar ist
     */
    public static boolean[] from(int startX, int startY, int width, int height, IntPredicate solid) {
        boolean[] reached = new boolean[width * height];
        ArrayDeque<Integer> open = new ArrayDeque<>();
        int start = startY * width + startX;
        if (!solid.test(start)) {
            reached[start] = true;
            open.add(start);
        }
        while (!open.isEmpty()) {
            int index = open.remove();
            int x = index % width;
            if (x > 0) {
                visit(index - 1, reached, open, solid);
            }
            if (x < width - 1) {
                visit(index + 1, reached, open, solid);
            }
            if (index >= width) {
                visit(index - width, reached, open, solid);
            }
            if (index < width * (height - 1)) {
                visit(index + width, reached, open, solid);
            }
        }
        return reached;
    }

    private static void visit(int index, boolean[] reached, ArrayDeque<Integer> open, IntPredicate solid) {
        if (!reached[index] && !solid.test(index)) {
            reached[index] = true;
            open.add(index);
        }
    }
}
