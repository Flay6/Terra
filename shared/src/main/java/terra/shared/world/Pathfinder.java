package terra.shared.world;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.PriorityQueue;

/** A*-Suche über freie Tiles in acht Richtungen. Schräg geht es nur, wenn beide Nachbarn frei sind. */
public final class Pathfinder {
    public record Tile(int x, int y) {
    }

    private record Open(int index, int estimate) {
    }

    private static final int STRAIGHT = 10;
    private static final int DIAGONAL = 14;

    private final TileMap map;
    private final int[] cost;
    private final int[] previous;

    public Pathfinder(TileMap map) {
        this.map = map;
        cost = new int[map.width() * map.height()];
        previous = new int[cost.length];
    }

    /**
     * Kürzester Weg ohne das Starttile.
     *
     * @param maxVisited bricht die Suche nach so vielen Tiles ab
     * @return leer, wenn Start und Ziel gleich sind oder kein Weg gefunden wurde
     */
    public Deque<Tile> find(int startX, int startY, int goalX, int goalY, int maxVisited) {
        Deque<Tile> path = new ArrayDeque<>();
        if (map.isSolid(startX, startY) || map.isSolid(goalX, goalY)) {
            return path;
        }
        Arrays.fill(cost, Integer.MAX_VALUE);
        int start = index(startX, startY);
        int goal = index(goalX, goalY);
        PriorityQueue<Open> open = new PriorityQueue<>((a, b) -> a.estimate() != b.estimate()
                ? Integer.compare(a.estimate(), b.estimate()) : Integer.compare(a.index(), b.index()));
        cost[start] = 0;
        open.add(new Open(start, distance(startX, startY, goalX, goalY)));
        for (int visited = 0; visited < maxVisited && !open.isEmpty(); visited++) {
            Open current = open.remove();
            if (current.index() == goal) {
                for (int i = goal; i != start; i = previous[i]) {
                    path.addFirst(new Tile(i % map.width(), i / map.width()));
                }
                return path;
            }
            int x = current.index() % map.width();
            int y = current.index() / map.width();
            if (current.estimate() > cost[current.index()] + distance(x, y, goalX, goalY)) {
                continue;
            }
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    visit(open, x, y, dx, dy, goalX, goalY);
                }
            }
        }
        return path;
    }

    private void visit(PriorityQueue<Open> open, int x, int y, int dx, int dy, int goalX, int goalY) {
        if (map.isSolid(x + dx, y + dy) || map.isSolid(x + dx, y) || map.isSolid(x, y + dy)) {
            return;
        }
        int next = index(x + dx, y + dy);
        int total = cost[index(x, y)] + (dx != 0 && dy != 0 ? DIAGONAL : STRAIGHT);
        if (total < cost[next]) {
            cost[next] = total;
            previous[next] = index(x, y);
            open.add(new Open(next, total + distance(x + dx, y + dy, goalX, goalY)));
        }
    }

    private static int distance(int x, int y, int goalX, int goalY) {
        int dx = Math.abs(x - goalX);
        int dy = Math.abs(y - goalY);
        return STRAIGHT * Math.max(dx, dy) + (DIAGONAL - STRAIGHT) * Math.min(dx, dy);
    }

    private int index(int x, int y) {
        return y * map.width() + x;
    }
}
