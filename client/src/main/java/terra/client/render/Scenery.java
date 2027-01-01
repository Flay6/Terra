package terra.client.render;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import terra.shared.base.BaseState;
import terra.shared.base.BuildingType;
import terra.shared.core.GameConstants;
import terra.shared.core.SplitMix64;
import terra.shared.world.TileMap;
import terra.shared.world.TileType;

/**
 * Streut Bäume, Büsche und Kleinpflanzen aus dem Seed über die Karte. Nur Darstellung, darum läuft das
 * allein im Client; aus gleichem Seed entsteht trotzdem bei allen Spielern dasselbe Bild.
 */
final class Scenery {
    private static final int TILE = GameConstants.TILE_SIZE;
    private static final long STREAM_SCENERY = 50;
    /** Höhe der Streifen, in denen die Dinge nach Tiefe sortiert liegen. */
    static final int ROW_HEIGHT = TILE;

    /** Ein Tile voller Stacheln, linke untere Ecke in Pixeln. */
    record Spikes(int x, int y, TileType type) {
    }

    private final TileMap map;
    private final Terrain terrain;
    private final SplitMix64 random;
    private final ValueNoise tall;
    private final ValueNoise white;
    private final ValueNoise yellow;
    private final ValueNoise violet;
    private final ValueNoise pink;
    private final ValueNoise conifers;
    private final List<List<Prop>> rows = new ArrayList<>();
    private final List<Prop> torches = new ArrayList<>();
    /** Dinge, die sich im Spiel ändern können, nach Tile. */
    private final Map<Integer, Prop> furniture = new HashMap<>();
    private final Map<BuildingType, Prop> buildings = new EnumMap<>(BuildingType.class);
    private final List<Spikes> spikes = new ArrayList<>();

    Scenery(TileMap map, Terrain terrain, long seed) {
        this.map = map;
        this.terrain = terrain;
        random = SplitMix64.stream(seed, STREAM_SCENERY);
        tall = new ValueNoise(seed + 301, 0);
        white = new ValueNoise(seed + 302, 0);
        yellow = new ValueNoise(seed + 303, 0);
        violet = new ValueNoise(seed + 304, 0);
        pink = new ValueNoise(seed + 305, 0);
        conifers = new ValueNoise(seed + 306, 0);
        for (int y = 0; y < map.height(); y++) {
            rows.add(new ArrayList<>());
        }
        for (int y = 0; y < map.height(); y++) {
            for (int x = 0; x < map.width(); x++) {
                fill(x, y);
            }
        }
        rows.forEach(row -> row.sort(Comparator.comparingInt(Prop::y).reversed()));
    }

    /** Alle Dinge mit Fußpunkt in diesem Streifen, die hinteren zuerst. */
    List<Prop> row(int index) {
        return rows.get(index);
    }

    int rowCount() {
        return rows.size();
    }

    List<Prop> torches() {
        return torches;
    }

    /** Flach im Boden, darum getrennt von allem, was nach Tiefe sortiert wird. */
    List<Spikes> spikes() {
        return spikes;
    }

    /** Truhen, Runen, Tore und Portale. */
    Collection<Prop> furniture() {
        return furniture.values();
    }

    /** Übernimmt ein Tile, das sich im Spiel geändert hat. */
    void change(int tileX, int tileY, TileType type) {
        Prop old = furniture.remove(key(tileX, tileY));
        if (old != null) {
            rowOf(old).remove(old);
        }
        Prop added = furnish(tileX, tileY, type);
        if (added != null) {
            rowOf(added).sort(Comparator.comparingInt(Prop::y).reversed());
        }
    }

    /** Zeigt die Gebäude in ihrer jetzigen Ausbaustufe. Außerhalb der Basis passiert nichts. */
    void show(BaseState base) {
        for (Map.Entry<BuildingType, Prop> entry : buildings.entrySet()) {
            Prop old = entry.getValue();
            if (old.variant() != lookOf(base.level(entry.getKey()))) {
                rowOf(old).remove(old);
                Prop added = place(entry.getKey(), base.level(entry.getKey()));
                rowOf(added).sort(Comparator.comparingInt(Prop::y).reversed());
            }
        }
    }

    Collection<Prop> buildings() {
        return buildings.values();
    }

    private Prop place(BuildingType type, int level) {
        Prop prop = new Prop(SpriteSheet.named("building_" + type.id()), lookOf(level),
                (map.spawnTileX() + type.left()) * TILE + type.width() * TILE / 2,
                (map.spawnTileY() + type.bottom()) * TILE + 1, 0, 0, true, 0, false);
        buildings.put(type, prop);
        add(prop);
        return prop;
    }

    /** Spalte im Bild: Baustelle, dann ein neues Aussehen auf den Stufen 1, 4, 7 und 10. */
    static int lookOf(int level) {
        return (level + 2) / 3;
    }

    /** Liefert {@code null}, wenn an dieser Stelle nichts steht. */
    private Prop furnish(int tileX, int tileY, TileType type) {
        SpriteSheet sheet;
        int variant = 0;
        switch (type) {
            case GATE -> {
                sheet = SpriteSheet.GATE;
                variant = Math.floorMod(tileX + tileY, sheet.columns());
            }
            case CHEST -> sheet = SpriteSheet.CHEST;
            case CHEST_OPEN -> {
                sheet = SpriteSheet.CHEST;
                variant = 1;
            }
            case RUNE_OFF -> sheet = SpriteSheet.RUNE;
            case RUNE_ON -> {
                sheet = SpriteSheet.RUNE;
                variant = 1;
            }
            case PORTAL, PORTAL_CLOSED -> sheet = SpriteSheet.PORTAL;
            default -> {
                return null;
            }
        }
        Prop prop = new Prop(sheet, variant, tileX * TILE + TILE / 2, tileY * TILE + 1, 0, 0, true, 0,
                type == TileType.RUNE_ON || type == TileType.PORTAL);
        furniture.put(key(tileX, tileY), prop);
        add(prop);
        return prop;
    }

    private int key(int tileX, int tileY) {
        return tileY * map.width() + tileX;
    }

    private List<Prop> rowOf(Prop prop) {
        return rows.get(Math.clamp(prop.y() / ROW_HEIGHT, 0, rows.size() - 1));
    }

    private void fill(int tileX, int tileY) {
        switch (map.get(tileX, tileY)) {
            case TREE -> tree(tileX, tileY);
            case BUSH -> solid(SpriteSheet.BUSH, tileX, tileY, 1, 0.9f);
            case ROCK -> solid(random.nextInt(7) == 0 ? SpriteSheet.STUMP : SpriteSheet.ROCK, tileX, tileY, 0, 0);
            case TORCH -> torches.add(solid(SpriteSheet.TORCH, tileX, tileY, 0, 0));
            case WATER -> waterPlants(tileX, tileY);
            case SPIKES_A, SPIKES_B -> spikes.add(new Spikes(tileX * TILE, tileY * TILE, map.get(tileX, tileY)));
            case GATE, CHEST, CHEST_OPEN, RUNE_OFF, RUNE_ON, PORTAL, PORTAL_CLOSED ->
                    furnish(tileX, tileY, map.get(tileX, tileY));
            case BUILDING -> {
                BuildingType type = BuildingType.at(map, tileX, tileY);
                if (tileX == map.spawnTileX() + type.left() && tileY == map.spawnTileY() + type.bottom()) {
                    place(type, 0);
                }
                // Nichts wächst dort, wo ein Haus steht.
                return;
            }
            case GRASS, PATH -> {
                // Nur Bodenbewuchs, der folgt für alle Tiles.
            }
        }
        if (map.get(tileX, tileY) != TileType.WATER) {
            int attempts = 5 + random.nextInt(3);
            for (int i = 0; i < attempts; i++) {
                plant(tileX * TILE + random.nextInt(TILE), tileY * TILE + random.nextInt(TILE));
            }
        }
    }

    private void tree(int tileX, int tileY) {
        float zone = conifers.layered(tileX / 11f, tileY / 11f, 2);
        int roll = random.nextInt(10);
        SpriteSheet sheet;
        if (zone > 0.6f) {
            sheet = roll < 7 ? SpriteSheet.PINE : SpriteSheet.OAK;
        } else if (zone < 0.36f) {
            sheet = roll < 5 ? SpriteSheet.BIRCH : SpriteSheet.LINDEN;
        } else {
            sheet = roll < 6 ? SpriteSheet.OAK : roll < 9 ? SpriteSheet.LINDEN : SpriteSheet.PINE;
        }
        solid(sheet, tileX, tileY, 2.4f, sheet == SpriteSheet.PINE ? 0.7f : 1.15f);
    }

    private Prop solid(SpriteSheet sheet, int tileX, int tileY, float sway, float flutter) {
        int jitter = sheet == SpriteSheet.TORCH ? 0 : 2;
        Prop prop = new Prop(sheet, random.nextInt(sheet.columns()),
                tileX * TILE + TILE / 2 + random.nextInt(-jitter, jitter), tileY * TILE + 2 + random.nextInt(0, jitter),
                sway, flutter, true, 0, false);
        add(prop);
        return prop;
    }

    private void waterPlants(int tileX, int tileY) {
        int x = tileX * TILE + random.nextInt(TILE);
        int y = tileY * TILE + random.nextInt(TILE);
        float depth = terrain.water(x, y);
        if (depth > 0.5f && depth < 0.72f && random.nextInt(3) == 0) {
            small(SpriteSheet.REEDS, x, y, 2.6f);
        } else if (depth > 0.9f && random.nextInt(9) == 0) {
            small(SpriteSheet.LILY_PAD, x, y, 0);
        }
    }

    private void plant(int x, int y) {
        float wet = terrain.water(x, y);
        float trodden = terrain.path(x, y);
        if (wet > 0.44f || trodden > 0.47f) {
            return;
        }
        if (wet > 0.3f) {
            if (random.nextInt(3) == 0) {
                small(SpriteSheet.REEDS, x, y, 2.6f);
            }
            return;
        }
        float shade = terrain.forest(x, y);
        if (trodden > 0.25f) {
            small(SpriteSheet.SHORT_GRASS, x, y, 1.2f);
        } else if (shade > 0.55f) {
            forestPlant(x, y);
        } else {
            meadowPlant(x, y);
        }
    }

    private void forestPlant(int x, int y) {
        int roll = random.nextInt(100);
        if (roll < 16) {
            small(SpriteSheet.FERN, x, y, 1.4f);
        } else if (roll < 40) {
            small(SpriteSheet.LITTER, x, y, 0);
        } else if (roll < 42) {
            small(SpriteSheet.MUSHROOMS, x, y, 0);
        } else if (roll < 75) {
            small(SpriteSheet.SHORT_GRASS, x, y, 1.2f);
        }
    }

    /** Blumen und hohe Gräser wachsen in Flecken, deren Ränder dünner besetzt sind. */
    private void meadowPlant(int x, int y) {
        boolean dry = terrain.meadow(x, y) > 0.5f;
        if (inPatch(violet, x, y, 0.69f)) {
            small(SpriteSheet.VIOLET_FLOWERS, x, y, 2.4f);
        } else if (inPatch(white, x, y, 0.68f)) {
            small(SpriteSheet.WHITE_FLOWERS, x, y, 2.2f);
        } else if (inPatch(yellow, x, y, 0.69f)) {
            small(SpriteSheet.YELLOW_FLOWERS, x, y, 2.2f);
        } else if (inPatch(pink, x, y, 0.71f)) {
            small(SpriteSheet.PINK_FLOWERS, x, y, 2.2f);
        } else if (inPatch(tall, x, y, dry ? 0.47f : 0.53f)) {
            small(dry ? SpriteSheet.GOLDEN_GRASS : SpriteSheet.TALL_GRASS, x, y, 4);
        } else if (random.nextInt(100) < 50) {
            small(SpriteSheet.SHORT_GRASS, x, y, 1.2f);
        }
    }

    private boolean inPatch(ValueNoise noise, int x, int y, float threshold) {
        return noise.layered(x / 62f, y / 46f, 2) + random.nextInt(-9, 9) / 100f > threshold && random.nextInt(4) > 0;
    }

    private void small(SpriteSheet sheet, int x, int y, float sway) {
        add(new Prop(sheet, random.nextInt(sheet.columns()), x, y, sway, 0, false, random.nextInt(1000) / 1000f, false));
    }

    private void add(Prop prop) {
        rowOf(prop).add(prop);
    }
}
