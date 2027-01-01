package terra.shared.world;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.CRC32;

import terra.shared.core.SplitMix64;
import terra.shared.data.WorldMapConfig;

/**
 * Endlose Weltkarte aus dem Welt-Seed. Sie entsteht in Abschnitten von zehn Leveln, erst wenn jemand danach fragt,
 * und nur die zuletzt benutzten bleiben im Speicher. Rechnet nur mit Ganzzahlen, damit Server und Clients
 * überall dieselbe Karte erhalten. Nicht für mehrere Threads gedacht.
 */
public final class WorldMap {
    /** Technische Grenze für Zahlen und Nachrichten, im Spiel nicht erreichbar. */
    public static final int MAX_LEVEL = 1_000_000;
    public static final int CHUNK_LEVELS = 10;
    /** Reicht für den kleinsten Maßstab der Anzeige samt Rand. */
    static final int MAX_CHUNKS = 12;
    /** Abstand zweier Level und zweier Spuren. */
    public static final int LEVEL_SPACING = 100;
    public static final int LANE_SPACING = 60;
    private static final int JITTER_X = 16;
    private static final int JITTER_Y = 11;
    private static final int CHECKED_CHUNKS = 4;
    private static final long STREAM_NODES = 1L << 40;
    private static final long STREAM_PATHS = 2L << 40;

    private final long seed;
    private final WorldMapConfig config;
    /** Je Abschnitt eine Liste der Knoten für jedes Level. */
    private final Map<Integer, List<List<MapNode>>> chunks = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Integer, List<List<MapNode>>> eldest) {
            return size() > MAX_CHUNKS;
        }
    };

    public WorldMap(long seed, WorldMapConfig config) {
        this.seed = seed;
        this.config = config;
    }

    /** Alle Knoten eines Levels von unten nach oben, leer außerhalb der Karte. */
    public List<MapNode> nodes(int level) {
        if (level < 1 || level > MAX_LEVEL) {
            return List.of();
        }
        int index = (level - 1) / CHUNK_LEVELS;
        // Kein computeIfAbsent: Das verträgt sich nicht mit dem Verdrängen alter Abschnitte.
        List<List<MapNode>> chunk = chunks.get(index);
        if (chunk == null) {
            chunk = generate(index);
            chunks.put(index, chunk);
        }
        return chunk.get((level - 1) % CHUNK_LEVELS);
    }

    /** Knoten zu einer Nummer oder {@code null}, wenn es ihn nicht gibt. */
    public MapNode node(int id) {
        for (MapNode node : nodes(MapNode.levelOf(id))) {
            if (node.id() == id) {
                return node;
            }
        }
        return null;
    }

    /** Alle direkt verbundenen Knoten, zurück und voraus. Die Basis gehört nicht dazu. */
    public List<MapNode> neighbors(MapNode node) {
        List<MapNode> result = new ArrayList<>();
        for (MapNode before : nodes(node.level() - 1)) {
            if (before.next().contains(node.id())) {
                result.add(before);
            }
        }
        for (MapNode after : nodes(node.level() + 1)) {
            if (node.next().contains(after.id())) {
                result.add(after);
            }
        }
        return result;
    }

    /** Vergleichswert über den Anfang der Karte. Er fällt auf, wenn zwei Seiten verschiedene Karten erzeugen. */
    public int checksum() {
        CRC32 crc = new CRC32();
        for (int level = 1; level <= CHECKED_CHUNKS * CHUNK_LEVELS; level++) {
            crc.update(nodes(level).toString().getBytes(StandardCharsets.UTF_8));
        }
        return (int) crc.getValue();
    }

    int chunksInMemory() {
        return chunks.size();
    }

    private List<List<MapNode>> generate(int index) {
        int first = index * CHUNK_LEVELS + 1;
        List<List<MapNode>> levels = new ArrayList<>(CHUNK_LEVELS);
        List<Integer> lanes = lanes(first);
        for (int level = first; level < first + CHUNK_LEVELS; level++) {
            // Die Spuren hängen nur vom Level ab, darum passen auch Abschnitte zusammen, die einzeln entstehen.
            List<Integer> following = level < MAX_LEVEL ? lanes(level + 1) : List.of();
            levels.add(column(level, lanes, following));
            lanes = following;
        }
        return levels;
    }

    /** Belegte Spuren eines Levels, aufsteigend. */
    private List<Integer> lanes(int level) {
        SplitMix64 random = SplitMix64.stream(seed, STREAM_NODES + level);
        int count = config.isBossLevel(level) ? config.bossNodes()
                : random.nextInt(config.minNodes(), config.maxNodes());
        List<Integer> lanes = new ArrayList<>();
        for (int lane = 0; lane < MapNode.LANES; lane++) {
            lanes.add(lane);
        }
        while (lanes.size() > count) {
            lanes.remove(random.nextInt(lanes.size()));
        }
        return lanes;
    }

    private List<MapNode> column(int level, List<Integer> lanes, List<Integer> following) {
        SplitMix64 random = SplitMix64.stream(seed, STREAM_PATHS + level);
        List<List<Integer>> paths = connect(level, lanes, following, random);
        List<MapNode> nodes = new ArrayList<>();
        for (int i = 0; i < lanes.size(); i++) {
            int lane = lanes.get(i);
            int x = level * LEVEL_SPACING + random.nextInt(-JITTER_X, JITTER_X);
            int y = (lane - MapNode.LANES / 2) * LANE_SPACING + random.nextInt(-JITTER_Y, JITTER_Y);
            nodes.add(new MapNode(MapNode.idOf(level, lane), level, lane, x, y, config.type(level, random),
                    paths.get(i)));
        }
        return Collections.unmodifiableList(nodes);
    }

    /**
     * Verbindet zwei Level von unten nach oben wie eine Treppe. So kreuzen sich keine Wege, und jeder Knoten hat
     * mindestens einen Weg zurück und einen voraus.
     */
    private static List<List<Integer>> connect(int level, List<Integer> from, List<Integer> to, SplitMix64 random) {
        List<List<Integer>> paths = new ArrayList<>();
        from.forEach(lane -> paths.add(new ArrayList<>()));
        if (to.isEmpty()) {
            return paths;
        }
        int a = 0;
        int b = 0;
        paths.getFirst().add(MapNode.idOf(level + 1, to.getFirst()));
        while (a < from.size() - 1 || b < to.size() - 1) {
            boolean moveA = b == to.size() - 1;
            boolean moveB = a == from.size() - 1;
            if (!moveA && !moveB) {
                int onlyA = cost(from.get(a + 1), to.get(b), random);
                int onlyB = cost(from.get(a), to.get(b + 1), random);
                int both = cost(from.get(a + 1), to.get(b + 1), random);
                moveA = onlyA <= onlyB || both <= onlyB;
                moveB = onlyB < onlyA || both <= onlyA;
            }
            a += moveA ? 1 : 0;
            b += moveB ? 1 : 0;
            paths.get(a).add(MapNode.idOf(level + 1, to.get(b)));
        }
        return paths;
    }

    /** Kurze Wege sind wahrscheinlicher, der Zufall sorgt für Abwechslung. */
    private static int cost(int laneA, int laneB, SplitMix64 random) {
        return Math.abs(laneA - laneB) * 4 + random.nextInt(7);
    }
}
