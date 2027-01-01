package terra.shared.world;

/** Arten von Tiles. Die Nummer ist Teil des Netzwerkformats und der Prüfsumme. */
public enum TileType {
    GRASS(0, false),
    PATH(1, false),
    WATER(2, true),
    ROCK(3, true),
    BUSH(4, true),
    TREE(5, true),
    TORCH(6, true),
    /** Versperrt den Weg, bis der Raum davor geschafft ist. Wird dann zu {@link #PATH}. */
    GATE(7, true),
    /** Stacheln in zwei Gruppen, die abwechselnd zustoßen. */
    SPIKES_A(8, false),
    SPIKES_B(9, false),
    CHEST(10, true),
    CHEST_OPEN(11, true),
    RUNE_OFF(12, true),
    RUNE_ON(13, true),
    PORTAL(14, true),
    /** Ausgang im Zielraum, solange dort noch Gegner leben. */
    PORTAL_CLOSED(15, true),
    /** Bauplatz in der Basis. Was dort steht, hängt vom Ausbau ab, das Tile bleibt gleich. */
    BUILDING(16, true);

    private static final TileType[] BY_ID = new TileType[values().length];

    static {
        for (TileType type : values()) {
            BY_ID[type.id] = type;
        }
    }

    private final byte id;
    private final boolean solid;

    TileType(int id, boolean solid) {
        this.id = (byte) id;
        this.solid = solid;
    }

    public byte id() {
        return id;
    }

    public boolean solid() {
        return solid;
    }

    /** Über Wasser fliegen Geschosse hinweg. */
    public boolean blocksShots() {
        return solid && this != WATER;
    }

    public boolean isSpikes() {
        return this == SPIKES_A || this == SPIKES_B;
    }

    /** Lässt sich mit der Taste zum Interagieren benutzen. */
    public boolean isUsable() {
        return this == CHEST || this == RUNE_OFF || this == RUNE_ON || this == PORTAL;
    }

    public static boolean isKnown(int id) {
        return id >= 0 && id < BY_ID.length;
    }

    public static TileType byId(int id) {
        return BY_ID[id];
    }
}
