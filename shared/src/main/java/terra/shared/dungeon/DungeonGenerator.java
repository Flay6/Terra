package terra.shared.dungeon;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import terra.shared.core.SplitMix64;
import terra.shared.data.DungeonConfig;
import terra.shared.dungeon.DungeonLayout.Cell;
import terra.shared.world.MapNode;
import terra.shared.world.NodeType;
import terra.shared.world.Pathfinder.Tile;
import terra.shared.world.TileMap;
import terra.shared.world.TileType;

/**
 * Erzeugt einen Walddungeon aus Welt-Seed und Knoten-ID. Rechnet nur mit Ganzzahlen, damit Server und
 * Client überall denselben Dungeon erhalten.
 */
public final class DungeonGenerator {
    private static final int MAX_ATTEMPTS = 500;
    private static final int CELL_WIDTH = 27;
    private static final int CELL_HEIGHT = 21;
    /** So viel Wald bleibt zwischen Raum und Rand des Rasterfelds. */
    private static final int MARGIN = 4;
    private static final int MIN_ROOM_WIDTH = 13;
    private static final int MAX_ROOM_WIDTH = CELL_WIDTH - 2 * MARGIN;
    private static final int MIN_ROOM_HEIGHT = 10;
    private static final int MAX_ROOM_HEIGHT = CELL_HEIGHT - 2 * MARGIN;
    private static final int PUZZLE_ROOM_WIDTH = 17;
    /** Abstand der Gänge zu den Ecken, damit abgerundete Ecken keinen Eingang verbauen. */
    private static final int DOOR_MARGIN = 3;
    private static final int RUNE_SPACING = 3;
    private static final int MIN_RUNES = 3;
    private static final int MAX_RUNES = 5;
    private static final int LEVELS_PER_RUNE = 8;
    private static final int OBSTACLE_ATTEMPTS = 14;
    /** Baumkronen sind groß: So weit darunter darf kein Baum stehen, sonst verdeckt er den Raum. */
    private static final int CROWN_HEIGHT = 7;
    private static final int CROWN_REACH = 3;
    private static final int TREE_SPACING = 2;

    private static final long STREAM_LAYOUT = 1;
    private static final long STREAM_ROOMS = 2;
    private static final long STREAM_CONTENT = 3;
    private static final long STREAM_FOREST = 4;

    private final long seed;
    private final int level;
    private final NodeType type;
    private final List<Cell> cells;
    private final int width;
    private final int height;
    /** {@code null} heißt: noch Wald, wird zum Schluss bepflanzt. */
    private final TileType[] tiles;
    private final List<Room> rooms = new ArrayList<>();
    private final List<List<Tile>> gates = new ArrayList<>();

    private DungeonGenerator(long seed, int level, NodeType type, List<Cell> cells) {
        int firstColumn = cells.stream().mapToInt(Cell::column).min().orElseThrow();
        int firstRow = cells.stream().mapToInt(Cell::row).min().orElseThrow();
        this.seed = seed;
        this.level = level;
        this.type = type;
        this.cells = cells.stream().map(cell -> new Cell(cell.column() - firstColumn, cell.row() - firstRow,
                cell.parent(), cell.type())).toList();
        this.width = (this.cells.stream().mapToInt(Cell::column).max().orElseThrow() + 1) * CELL_WIDTH;
        this.height = (this.cells.stream().mapToInt(Cell::row).max().orElseThrow() + 1) * CELL_HEIGHT;
        this.tiles = new TileType[width * height];
    }

    /** Seed eines Dungeons. Gemischt, damit benachbarte Knoten und Welten nichts gemeinsam haben. */
    public static long seedOf(long worldSeed, long nodeId) {
        return SplitMix64.mix(worldSeed + SplitMix64.mix(nodeId));
    }

    /** Dungeon hinter einem Knoten der Weltkarte. */
    public static Dungeon generate(long worldSeed, MapNode node, DungeonConfig config) {
        return generate(worldSeed, node.id(), node.level(), node.type(), config);
    }

    static Dungeon generate(long worldSeed, long nodeId, int level, NodeType type, DungeonConfig config) {
        if (level < 1) {
            throw new IllegalArgumentException("Ungültiges Level: " + level);
        }
        long seed = seedOf(worldSeed, nodeId);
        RoomType goal = DungeonConfig.isBossLevel(level) ? RoomType.BOSS : RoomType.GOAL;
        int chambers = type == NodeType.TREASURE ? config.treasureChambers() : 0;
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            long attemptSeed = seed + attempt;
            List<Cell> cells = DungeonLayout.tryBuild(config.rooms(level), chambers, goal,
                    SplitMix64.stream(attemptSeed, STREAM_LAYOUT));
            if (cells != null) {
                Dungeon dungeon = new DungeonGenerator(attemptSeed, level, type, cells).build();
                if (DungeonCheck.isPlayable(dungeon)) {
                    return dungeon;
                }
            }
        }
        throw new IllegalStateException("Kein spielbarer Dungeon für Seed " + seed + " auf Level " + level);
    }

    private Dungeon build() {
        placeRooms();
        rooms.forEach(this::carveRoom);
        for (Room room : rooms) {
            if (room.parent() >= 0) {
                connect(rooms.get(room.parent()), room);
            }
        }
        SplitMix64 random = SplitMix64.stream(seed, STREAM_CONTENT);
        List<Room> finished = new ArrayList<>();
        for (Room room : rooms) {
            finished.add(new Room(room.index(), room.type(), room.left(), room.bottom(), room.width(), room.height(),
                    room.parent(), gates.get(room.index()), furnish(room, random)));
        }
        finished.forEach(this::placeTorches);
        growForest();
        Room start = finished.getFirst();
        return new Dungeon(level, type, new TileMap(width, height, tiles, start.centerX(), start.centerY() - 1),
                finished);
    }

    private void placeRooms() {
        SplitMix64 random = SplitMix64.stream(seed, STREAM_ROOMS);
        for (Cell cell : cells) {
            int minWidth = cell.type() == RoomType.PUZZLE ? PUZZLE_ROOM_WIDTH : MIN_ROOM_WIDTH;
            int roomWidth = random.nextInt(minWidth, MAX_ROOM_WIDTH);
            int roomHeight = random.nextInt(MIN_ROOM_HEIGHT, MAX_ROOM_HEIGHT);
            int left = cell.column() * CELL_WIDTH + MARGIN + random.nextInt(MAX_ROOM_WIDTH - roomWidth + 1);
            int bottom = cell.row() * CELL_HEIGHT + MARGIN + random.nextInt(MAX_ROOM_HEIGHT - roomHeight + 1);
            rooms.add(new Room(rooms.size(), cell.type(), left, bottom, roomWidth, roomHeight, cell.parent(),
                    List.of(), List.of()));
            gates.add(new ArrayList<>());
        }
    }

    /** Rechteck mit abgerundeten Ecken. */
    private void carveRoom(Room room) {
        TileType floor = room.type() == RoomType.TRAP ? TileType.PATH : TileType.GRASS;
        for (int y = 0; y < room.height(); y++) {
            for (int x = 0; x < room.width(); x++) {
                int corner = Math.min(x, room.width() - 1 - x) + Math.min(y, room.height() - 1 - y);
                if (corner >= 2) {
                    set(room.left() + x, room.bottom() + y, floor);
                }
            }
        }
    }

    /** Drei Tiles breiter Gang mit einem Knick genau zwischen den beiden Rasterfeldern. */
    private void connect(Room from, Room to) {
        SplitMix64 random = SplitMix64.stream(seed, STREAM_ROOMS + 100L * (to.index() + 1));
        Cell a = cells.get(from.index());
        Cell b = cells.get(to.index());
        boolean horizontal = a.row() == b.row();
        boolean forward = horizontal ? b.column() > a.column() : b.row() > a.row();
        Tile exit = door(from, horizontal, forward, random);
        Tile entry = door(to, horizontal, !forward, random);
        Tile bendA;
        Tile bendB;
        if (horizontal) {
            int x = Math.max(a.column(), b.column()) * CELL_WIDTH - 1;
            bendA = new Tile(x, exit.y());
            bendB = new Tile(x, entry.y());
        } else {
            int y = Math.max(a.row(), b.row()) * CELL_HEIGHT - 1;
            bendA = new Tile(exit.x(), y);
            bendB = new Tile(entry.x(), y);
        }
        trail(new Tile(from.centerX(), from.centerY()), exit, horizontal);
        trail(new Tile(to.centerX(), to.centerY()), entry, horizontal);
        corridor(exit, bendA);
        corridor(bendA, bendB);
        corridor(bendB, entry);
        if (from.type().locksExits()) {
            int step = forward ? 1 : -1;
            for (int side = -1; side <= 1; side++) {
                Tile gate = horizontal ? new Tile(exit.x() + step, exit.y() + side)
                        : new Tile(exit.x() + side, exit.y() + step);
                set(gate.x(), gate.y(), TileType.GATE);
                gates.get(from.index()).add(gate);
            }
        }
    }

    /** Mitte eines Durchgangs, noch innerhalb des Raums. */
    private static Tile door(Room room, boolean horizontal, boolean high, SplitMix64 random) {
        if (horizontal) {
            int y = random.nextInt(room.bottom() + DOOR_MARGIN, room.bottom() + room.height() - 1 - DOOR_MARGIN);
            return new Tile(high ? room.left() + room.width() - 1 : room.left(), y);
        }
        int x = random.nextInt(room.left() + DOOR_MARGIN, room.left() + room.width() - 1 - DOOR_MARGIN);
        return new Tile(x, high ? room.bottom() + room.height() - 1 : room.bottom());
    }

    private void corridor(Tile from, Tile to) {
        int stepX = Integer.signum(to.x() - from.x());
        int stepY = Integer.signum(to.y() - from.y());
        int x = from.x();
        int y = from.y();
        while (true) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    set(x + dx, y + dy, TileType.PATH);
                }
            }
            if (x == to.x() && y == to.y()) {
                return;
            }
            x += stepX;
            y += stepY;
        }
    }

    /** Trampelpfad von der Raummitte zum Durchgang, damit man den Weg erkennt. */
    private void trail(Tile center, Tile door, boolean horizontal) {
        int x = center.x();
        int y = center.y();
        while (x != door.x() || y != door.y()) {
            set(x, y, TileType.PATH);
            set(x + (horizontal ? 0 : 1), y + (horizontal ? 1 : 0), TileType.PATH);
            boolean alongX = x != door.x() && (y == door.y() || !horizontal);
            if (alongX) {
                x += Integer.signum(door.x() - x);
            } else {
                y += Integer.signum(door.y() - y);
            }
        }
    }

    /** Stellt den Inhalt auf und liefert, was sich darin benutzen lässt. */
    private List<Tile> furnish(Room room, SplitMix64 random) {
        int x = room.centerX();
        int y = room.centerY();
        return switch (room.type()) {
            case START -> List.of(place(x, y + 2, TileType.PORTAL));
            case COMBAT -> {
                scatterObstacles(room, random);
                yield List.of();
            }
            case TRAP -> {
                placeSpikes(room);
                yield List.of();
            }
            case PUZZLE -> placeRunes(room, random);
            case TREASURE -> List.of(place(x, y + 1, TileType.CHEST));
            case GOAL, BOSS -> {
                Tile exit = place(x, y + 2, TileType.PORTAL_CLOSED);
                scatterObstacles(room, random);
                yield List.of(exit);
            }
        };
    }

    private Tile place(int x, int y, TileType type) {
        set(x, y, type);
        return new Tile(x, y);
    }

    /** Einzelne Hindernisse als Deckung. Rundherum bleibt frei, darum versperren sie nie den Weg. */
    private void scatterObstacles(Room room, SplitMix64 random) {
        for (int i = 0; i < OBSTACLE_ATTEMPTS; i++) {
            int x = random.nextInt(room.left() + 1, room.left() + room.width() - 2);
            int y = random.nextInt(room.bottom() + 1, room.bottom() + room.height() - 2);
            TileType type = random.nextInt(3) == 0 ? TileType.BUSH : TileType.ROCK;
            boolean center = Math.abs(x - room.centerX()) <= 1 && Math.abs(y - room.centerY()) <= 1;
            if (!center && get(x, y) == TileType.GRASS && isOpenAround(x, y)) {
                set(x, y, type);
            }
        }
    }

    private boolean isOpenAround(int x, int y) {
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                TileType type = get(x + dx, y + dy);
                if (type == null || type.solid()) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Streifen quer zur Laufrichtung, dazwischen immer zwei sichere Reihen. */
    private void placeSpikes(Room room) {
        Cell before = cells.get(room.parent());
        boolean columns = before.row() == cells.get(room.index()).row();
        int length = columns ? room.width() : room.height();
        for (int y = 0; y < room.height(); y++) {
            for (int x = 0; x < room.width(); x++) {
                int along = columns ? x : y;
                int tileX = room.left() + x;
                int tileY = room.bottom() + y;
                if (along >= 2 && along < length - 2 && along % 4 >= 2 && get(tileX, tileY) != null) {
                    set(tileX, tileY, along / 4 % 2 == 0 ? TileType.SPIKES_A : TileType.SPIKES_B);
                }
            }
        }
    }

    private List<Tile> placeRunes(Room room, SplitMix64 random) {
        int stones = Math.min(MAX_RUNES, MIN_RUNES + level / LEVELS_PER_RUNE);
        int state = RunePuzzle.scrambled(stones, random);
        List<Tile> runes = new ArrayList<>();
        int first = room.centerX() - (stones - 1) * RUNE_SPACING / 2;
        for (int i = 0; i < stones; i++) {
            runes.add(place(first + i * RUNE_SPACING, room.centerY() + 1,
                    (state >> i & 1) == 1 ? TileType.RUNE_ON : TileType.RUNE_OFF));
        }
        return runes;
    }

    /** Fackeln stehen im Waldrand ober- und unterhalb des Raums. */
    private void placeTorches(Room room) {
        for (int x : new int[] {room.left() + 3, room.left() + room.width() - 4}) {
            for (int y : new int[] {room.bottom() - 1, room.bottom() + room.height()}) {
                if (get(x, y) == null) {
                    set(x, y, TileType.TORCH);
                }
            }
        }
    }

    private void growForest() {
        SplitMix64 random = SplitMix64.stream(seed, STREAM_FOREST);
        boolean[] open = new boolean[tiles.length];
        for (int i = 0; i < tiles.length; i++) {
            open[i] = tiles[i] != null && tiles[i] != TileType.TORCH;
        }
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (get(x, y) != null) {
                    continue;
                }
                if (random.nextInt(3) > 0 && !treeNear(x, y) && !coversFloor(open, x, y)) {
                    set(x, y, TileType.TREE);
                } else {
                    set(x, y, random.nextInt(9) == 0 ? TileType.ROCK : TileType.BUSH);
                }
            }
        }
    }

    private boolean treeNear(int x, int y) {
        for (int ny = y - TREE_SPACING; ny <= y; ny++) {
            for (int nx = x - TREE_SPACING; nx <= x + TREE_SPACING; nx++) {
                if (inside(nx, ny) && get(nx, ny) == TileType.TREE) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean coversFloor(boolean[] open, int x, int y) {
        for (int ny = y; ny <= Math.min(height - 1, y + CROWN_HEIGHT); ny++) {
            for (int nx = Math.max(0, x - CROWN_REACH); nx <= Math.min(width - 1, x + CROWN_REACH); nx++) {
                if (open[ny * width + nx]) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean inside(int x, int y) {
        return x >= 0 && y >= 0 && x < width && y < height;
    }

    private TileType get(int x, int y) {
        return tiles[y * width + x];
    }

    private void set(int x, int y, TileType type) {
        tiles[y * width + x] = type;
    }
}
