package terra.shared.data;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.zip.CRC32;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;

/** Alle aus JSON geladenen und geprüften Spielinhalte. */
public record GameData(PlayerConfig player, WorldConfig world, List<WeaponConfig> weapons,
                       List<ProjectileConfig> projectiles, List<EnemyConfig> enemies, BalancingConfig balancing,
                       DungeonConfig dungeon, WorldMapConfig worldMap, BaseConfig base, LootConfig loot) {
    /** Nummern von Waffen, Geschossen und Gegnern müssen im Netzwerkformat in ein Byte passen. */
    private static final int MAX_LIST_SIZE = 127;

    public GameData {
        weapons = List.copyOf(weapons);
        projectiles = List.copyOf(projectiles);
        enemies = List.copyOf(enemies);
        requireUnique("weapons.json", weapons.stream().map(WeaponConfig::id).toList());
        requireUnique("projectiles.json", projectiles.stream().map(ProjectileConfig::id).toList());
        requireUnique("enemies.json", enemies.stream().map(EnemyConfig::id).toList());
        for (WeaponConfig weapon : weapons) {
            weapon.validate(player);
            requireProjectile(projectiles, weapon.attack().projectile());
            requireProjectile(projectiles, weapon.special().projectile());
        }
        for (EnemyConfig enemy : enemies) {
            requireProjectile(projectiles, enemy.projectile());
        }
        worldMap.biomes().forEach(loot::biome);
    }

    public static GameData load() {
        return new GameData(open("/data/player.json", GameData::readPlayer),
                open("/data/world.json", GameData::readWorld),
                open("/data/weapons.json", reader ->
                        listOf("weapons.json", parse(reader, "weapons.json", WeaponConfig[].class))),
                open("/data/projectiles.json", GameData::readProjectiles),
                open("/data/enemies.json", GameData::readEnemies),
                open("/data/balancing.json", GameData::readBalancing),
                open("/data/dungeons.json", GameData::readDungeon),
                open("/data/worldmap.json", GameData::readWorldMap),
                open("/data/base.json", GameData::readBase),
                open("/data/loot.json", GameData::readLoot));
    }

    /**
     * Vergleichswert über alle Werte. Unterschiedliche Daten würden Vorhersage und Server auseinanderlaufen
     * lassen. Die Textform eines Records enthält immer alle Felder, auch künftige.
     */
    public int checksum() {
        CRC32 crc = new CRC32();
        crc.update(toString().getBytes(StandardCharsets.UTF_8));
        return (int) crc.getValue();
    }

    /** Nummer eines Geschosses zu seiner Kennung. */
    public int projectileIndex(String id) {
        for (int i = 0; i < projectiles.size(); i++) {
            if (projectiles.get(i).id().equals(id)) {
                return i;
            }
        }
        throw new DataException("Unbekanntes Geschoss: " + id);
    }

    static PlayerConfig readPlayer(Reader reader) {
        PlayerConfig config = parse(reader, "player.json", PlayerConfig.class);
        config.validate();
        return config;
    }

    static WorldConfig readWorld(Reader reader) {
        WorldConfig config = parse(reader, "world.json", WorldConfig.class);
        config.validate();
        return config;
    }

    static List<ProjectileConfig> readProjectiles(Reader reader) {
        List<ProjectileConfig> configs = listOf("projectiles.json", parse(reader, "projectiles.json",
                ProjectileConfig[].class));
        configs.forEach(ProjectileConfig::validate);
        return configs;
    }

    static List<EnemyConfig> readEnemies(Reader reader) {
        List<EnemyConfig> configs = listOf("enemies.json", parse(reader, "enemies.json", EnemyConfig[].class));
        configs.forEach(EnemyConfig::validate);
        return configs;
    }

    static BalancingConfig readBalancing(Reader reader) {
        BalancingConfig config = parse(reader, "balancing.json", BalancingConfig.class);
        config.validate();
        return config;
    }

    static DungeonConfig readDungeon(Reader reader) {
        DungeonConfig config = parse(reader, "dungeons.json", DungeonConfig.class);
        config.validate();
        return config;
    }

    static WorldMapConfig readWorldMap(Reader reader) {
        WorldMapConfig config = parse(reader, "worldmap.json", WorldMapConfig.class);
        config.validate();
        return config;
    }

    static BaseConfig readBase(Reader reader) {
        BaseConfig config = parse(reader, "base.json", BaseConfig.class);
        config.validate();
        return config;
    }

    static LootConfig readLoot(Reader reader) {
        LootConfig config = parse(reader, "loot.json", LootConfig.class);
        config.validate();
        return config;
    }

    static void requireInRange(String name, float value, float min, float max) {
        if (!(value >= min && value <= max)) {
            throw new DataException(name + " muss zwischen " + min + " und " + max + " liegen, ist aber " + value);
        }
    }

    static void requirePresent(String name, Object value) {
        if (value == null) {
            throw new DataException(name + " fehlt oder ist unbekannt");
        }
    }

    private static void requireUnique(String file, List<String> ids) {
        Set<String> unique = new HashSet<>(ids);
        if (ids.isEmpty() || ids.size() > MAX_LIST_SIZE || unique.size() != ids.size()) {
            throw new DataException(file + " braucht 1 bis " + MAX_LIST_SIZE + " Einträge mit verschiedenen Kennungen");
        }
    }

    private static void requireProjectile(List<ProjectileConfig> projectiles, String id) {
        if (id != null && projectiles.stream().noneMatch(projectile -> projectile.id().equals(id))) {
            throw new DataException("projectiles.json: " + id + " fehlt");
        }
    }

    private static <T> List<T> listOf(String name, T[] values) {
        if (Arrays.asList(values).contains(null)) {
            throw new DataException(name + " enthält einen leeren Eintrag");
        }
        return List.of(values);
    }

    private static <T> T open(String path, Function<Reader, T> parser) {
        try (InputStream stream = GameData.class.getResourceAsStream(path)) {
            if (stream == null) {
                throw new DataException("Datei fehlt: " + path);
            }
            return parser.apply(new InputStreamReader(stream, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new DataException("Datei nicht lesbar: " + path, e);
        }
    }

    private static <T> T parse(Reader reader, String name, Class<T> type) {
        T config;
        try {
            config = new Gson().fromJson(reader, type);
        } catch (JsonParseException | NumberFormatException e) {
            throw new DataException(name + " ist kein gültiges JSON", e);
        }
        if (config == null) {
            throw new DataException(name + " ist leer");
        }
        return config;
    }
}
