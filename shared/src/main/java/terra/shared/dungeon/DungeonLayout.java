package terra.shared.dungeon;

import java.util.ArrayList;
import java.util.List;

import terra.shared.core.SplitMix64;

/**
 * Verteilt Räume auf ein Raster: ein gewundener Hauptweg vom Start zum Ziel, dazu Abzweige mit Schätzen.
 * Die Räume bilden einen Baum, jeder Abzweig endet also in einem Raum, der sich lohnt.
 */
final class DungeonLayout {
    static final int COLUMNS = 6;
    static final int ROWS = 5;
    private static final int[][] STEPS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final int MAX_TRIES = 200;

    /** Raum auf dem Raster, {@code parent} ist die Stelle des Raums davor in der Liste. */
    record Cell(int column, int row, int parent, RoomType type) {
    }

    private final SplitMix64 random;
    private final List<Cell> cells = new ArrayList<>();

    private DungeonLayout(SplitMix64 random) {
        this.random = random;
    }

    /**
     * Liefert {@code null}, wenn sich die Räume in diesem Versuch gegenseitig verbaut haben.
     *
     * @param chambers zusätzliche Abzweige mit Schatzkammer, jeder bringt zwei weitere Räume mit
     */
    static List<Cell> tryBuild(int rooms, int chambers, RoomType goal, SplitMix64 random) {
        DungeonLayout layout = new DungeonLayout(random);
        int main = Math.max(5, rooms * 3 / 5);
        if (!layout.mainPath(main, goal) || !layout.branch(main, RoomType.PUZZLE)) {
            return null;
        }
        while (layout.cells.size() < rooms) {
            RoomType[] first = {RoomType.COMBAT, RoomType.TRAP, RoomType.PUZZLE};
            boolean added = rooms - layout.cells.size() >= 2
                    ? layout.branch(main, first[random.nextInt(first.length)])
                    : layout.add(random.nextInt(1, main - 2), RoomType.TREASURE);
            if (!added) {
                return null;
            }
        }
        for (int i = 0; i < chambers; i++) {
            if (!layout.branch(main, RoomType.COMBAT)) {
                return null;
            }
        }
        return layout.cells;
    }

    private boolean mainPath(int length, RoomType goal) {
        cells.add(new Cell(random.nextInt(COLUMNS), random.nextInt(ROWS), -1, RoomType.START));
        int trap = random.nextInt(2, length - 2);
        for (int i = 1; i < length; i++) {
            RoomType type;
            if (i == length - 1) {
                type = goal;
            } else if (i == trap) {
                type = RoomType.TRAP;
            } else if (i == 1 || cells.getLast().type() != RoomType.COMBAT) {
                type = RoomType.COMBAT;
            } else {
                int roll = random.nextInt(10);
                type = roll < 6 ? RoomType.COMBAT : roll < 8 ? RoomType.TRAP : RoomType.PUZZLE;
            }
            if (!add(i - 1, type)) {
                return false;
            }
        }
        return true;
    }

    /** Ein Raum mit einer Schatzkammer dahinter, irgendwo am Hauptweg zwischen Start und Ziel. */
    private boolean branch(int mainLength, RoomType first) {
        for (int i = 0; i < MAX_TRIES; i++) {
            int size = cells.size();
            if (add(random.nextInt(1, mainLength - 2), first)) {
                if (add(size, RoomType.TREASURE)) {
                    return true;
                }
                cells.removeLast();
            }
        }
        return false;
    }

    private boolean add(int parent, RoomType type) {
        Cell from = cells.get(parent);
        int offset = random.nextInt(STEPS.length);
        for (int i = 0; i < STEPS.length; i++) {
            int[] step = STEPS[(offset + i) % STEPS.length];
            int column = from.column() + step[0];
            int row = from.row() + step[1];
            boolean free = column >= 0 && row >= 0 && column < COLUMNS && row < ROWS
                    && cells.stream().noneMatch(cell -> cell.column() == column && cell.row() == row);
            if (free) {
                cells.add(new Cell(column, row, parent, type));
                return true;
            }
        }
        return false;
    }
}
