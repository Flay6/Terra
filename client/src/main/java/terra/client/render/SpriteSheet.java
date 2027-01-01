package terra.client.render;

import terra.shared.data.DataException;

/** Alle Bilddateien unter assets/sprites mit ihren Maßen. Spalten sind Varianten oder Animationsphasen. */
public enum SpriteSheet {
    OAK("tree_oak", 96, 128, 3, 1),
    LINDEN("tree_linden", 80, 108, 2, 1),
    BIRCH("tree_birch", 64, 96, 2, 1),
    PINE("tree_pine", 64, 116, 2, 1),
    BUSH("bush", 36, 28, 4, 1),
    ROCK("rock", 28, 22, 3, 1),
    STUMP("stump", 24, 20, 1, 1),
    TORCH("torch", 16, 30, 1, 1),
    FLAME("flame", 12, 16, 4, 1),
    SHORT_GRASS("grass_short", 12, 9, 6, 1),
    TALL_GRASS("grass_tall", 18, 20, 5, 1),
    GOLDEN_GRASS("grass_golden", 18, 24, 5, 1),
    FERN("fern", 26, 18, 2, 1),
    WHITE_FLOWERS("flowers_white", 16, 18, 3, 1),
    YELLOW_FLOWERS("flowers_yellow", 16, 18, 3, 1),
    PINK_FLOWERS("flowers_pink", 16, 18, 2, 1),
    VIOLET_FLOWERS("flowers_violet", 16, 20, 3, 1),
    MUSHROOMS("mushrooms", 14, 12, 2, 1),
    REEDS("reeds", 16, 26, 2, 1),
    LILY_PAD("lily_pad", 14, 9, 3, 1),
    LITTER("leaves_fallen", 14, 10, 4, 1),
    /** Zeilen in der Reihenfolge von {@link terra.shared.entity.Direction}, Spalten sind Laufphasen. */
    PLAYER_1("player1", 24, 32, 4, 4),
    PLAYER_2("player2", 24, 32, 4, 4),
    PLAYER_3("player3", 24, 32, 4, 4),
    PLAYER_4("player4", 24, 32, 4, 4),
    BUTTERFLY("butterfly", 9, 8, 3, 3),
    LEAF("leaf", 6, 6, 4, 2),
    GROUND_GRASS("ground_grass", 256, 256, 1, 1),
    GROUND_MEADOW("ground_meadow", 256, 256, 1, 1),
    GROUND_FOREST("ground_forest", 256, 256, 1, 1),
    GROUND_EARTH("ground_earth", 256, 256, 1, 1),
    GROUND_SHORE("ground_shore", 256, 256, 1, 1),
    GROUND_WATER("ground_water", 256, 256, 1, 1),
    /** Gegner. Zeilen: links, rechts. Spalten: 4 Laufphasen, Ausholen, Zuschlagen. */
    THORNLING("enemy_thornling", 32, 32, 6, 2),
    SPORELING("enemy_sporeling", 32, 32, 6, 2),
    /** Waffen zeigen nach rechts, der Griff liegt links. */
    SWORD("weapon_sword", 22, 9, 1, 1),
    BOW("weapon_bow", 14, 24, 1, 1),
    STAFF("weapon_staff", 24, 9, 1, 1),
    /** Geschosse fliegen nach rechts. */
    ARROW("shot_arrow", 16, 5, 1, 1),
    POWER_ARROW("shot_power_arrow", 26, 9, 2, 1),
    SPARK("shot_spark", 12, 12, 3, 1),
    FIREBALL("shot_fireball", 22, 18, 3, 1),
    SPORE("shot_spore", 14, 14, 3, 1),
    /** Schwerthieb nach rechts, die Mitte ist die Figur. */
    SLASH("slash", 80, 80, 4, 1),
    /** Einrichtung der Dungeons. Spalten der Stacheln: eingefahren, Warnung, halb und ganz ausgefahren. */
    SPIKES("spikes", 16, 16, 4, 1),
    GATE("gate", 20, 28, 3, 1),
    /** Zu und offen. */
    CHEST("chest", 24, 22, 2, 1),
    /** Dunkel und leuchtend. */
    RUNE("rune", 20, 30, 2, 1),
    RUNE_GLOW("rune_glow", 10, 14, 3, 1),
    PORTAL("portal", 48, 52, 1, 1),
    PORTAL_GLOW("portal_glow", 28, 36, 4, 1),
    /** Gebäude der Basis. Spalten: Baustelle, dann vier Ausbaustufen. */
    FORGE("building_forge", 96, 96, 5, 1),
    ALCHEMIST("building_alchemist", 96, 96, 5, 1),
    STORAGE("building_storage", 96, 96, 5, 1),
    TRAINING("building_training", 96, 96, 5, 1),
    TRADER("building_trader", 96, 96, 5, 1),
    /** Weltkarte. Biome in der Reihenfolge von {@link MapArt#BIOMES}, Knoten in der von NodeType. */
    MAP_TERRAIN("map_terrain", 128, 128, 6, 1),
    MAP_EDGE("map_edge", 32, 128, 6, 1),
    /** Zeilen sind die Biome. */
    MAP_DECOR("map_decor", 24, 24, 4, 6),
    /** Zeilen: offen, geschafft, gesperrt. */
    MAP_NODE("map_node", 22, 22, 5, 3),
    MAP_NODE_SMALL("map_node_small", 10, 10, 5, 3),
    MAP_BASE("map_base", 32, 30, 1, 1),
    MAP_SELECTION("map_selection", 30, 30, 1, 1),
    /** Hell, erst das Spiel färbt ihn. */
    MAP_PING("map_ping", 13, 18, 1, 1),
    MAP_FLAG("map_flag", 13, 18, 1, 1),
    /** Symbole der Anzeigen: Holz, Stein, Erz, Kern, Gold, Trank. */
    ICONS("icons", 13, 13, 6, 1);

    private final String name;
    private final int frameWidth;
    private final int frameHeight;
    private final int columns;
    private final int rows;

    SpriteSheet(String name, int frameWidth, int frameHeight, int columns, int rows) {
        this.name = name;
        this.frameWidth = frameWidth;
        this.frameHeight = frameHeight;
        this.columns = columns;
        this.rows = rows;
    }

    /** Bild zu einem Namen ohne Endung, zum Beispiel {@code enemy_thornling}. */
    public static SpriteSheet named(String name) {
        for (SpriteSheet sheet : values()) {
            if (sheet.name.equals(name)) {
                return sheet;
            }
        }
        throw new DataException("Zu " + name + " gibt es kein Bild in SpriteSheet");
    }

    boolean isBuilding() {
        return ordinal() >= FORGE.ordinal() && ordinal() <= TRADER.ordinal();
    }

    public String fileName() {
        return name + ".png";
    }

    public int frameWidth() {
        return frameWidth;
    }

    public int frameHeight() {
        return frameHeight;
    }

    public int columns() {
        return columns;
    }

    public int rows() {
        return rows;
    }

    public int width() {
        return frameWidth * columns;
    }

    public int height() {
        return frameHeight * rows;
    }

    /** Bodenflächen werden in die Karte eingerechnet, alles andere kommt in einen Texturatlas. */
    boolean isGround() {
        return ordinal() >= GROUND_GRASS.ordinal() && ordinal() <= GROUND_WATER.ordinal();
    }

    /** Weltkarte und Symbole liegen in einem eigenen Atlas. */
    boolean isMap() {
        return ordinal() >= MAP_TERRAIN.ordinal();
    }
}
