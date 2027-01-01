package terra.shared.world;

public enum TileType {
    GRASS(0, false),
    PATH(1, false),
    WATER(2, true),
    ROCK(3, true),
    BUSH(4, true),
    TREE(5, true),
    TORCH(6, true);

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

    static TileType byId(byte id) {
        return BY_ID[id];
    }
}
