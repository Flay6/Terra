package terra.client.art;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

import terra.client.render.SpriteSheet;

/** Erzeugt alle Grafiken unter assets/sprites. Gleicher Code ergibt immer gleiche Bilder. */
public final class ArtGenerator {
    private static final Ramp VIOLET = new Ramp(0x46357e, 0x5f4aa6, 0x7f68cb, 0xa593e6, 0xcfc4fa);

    private ArtGenerator() {
    }

    /** Argumente: Zielordner, danach wahlweise Dateinamen, sonst entstehen alle. */
    public static void main(String[] args) throws IOException {
        Path folder = Path.of(args[0]);
        Files.createDirectories(folder);
        for (SpriteSheet sheet : SpriteSheet.values()) {
            if (args.length > 1 && !java.util.List.of(args).contains(sheet.fileName())) {
                continue;
            }
            Canvas image = new Canvas(sheet.width(), sheet.height());
            for (int row = 0; row < sheet.rows(); row++) {
                for (int column = 0; column < sheet.columns(); column++) {
                    Canvas frame = frame(sheet, column, row);
                    image.draw(frame, column * sheet.frameWidth(), row * sheet.frameHeight());
                }
            }
            ImageIO.write(image.toImage(), "png", folder.resolve(sheet.fileName()).toFile());
        }
    }

    private static Canvas frame(SpriteSheet sheet, int column, int row) {
        int width = sheet.frameWidth();
        int height = sheet.frameHeight();
        long seed = sheet.ordinal() * 1000L + column;
        return switch (sheet) {
            case OAK -> Trees.broadleaf(width, height, seed, column == 1 ? Ramp.OAK_WARM : Ramp.OAK, Ramp.BARK);
            case LINDEN -> Trees.broadleaf(width, height, seed, Ramp.LINDEN, Ramp.BARK);
            case BIRCH -> Trees.broadleaf(width, height, seed, Ramp.OAK_WARM, Ramp.BIRCH);
            case PINE -> Trees.conifer(width, height, seed, Ramp.PINE);
            case BUSH -> Trees.bush(width, height, seed, column == 2 ? Ramp.LINDEN : Ramp.OAK,
                    column == 1 ? 0xe6d9ef : column == 3 ? 0xc8403a : 0);
            case ROCK -> Plants.rock(width, height, seed);
            case STUMP -> Plants.stump(width, height);
            case TORCH -> Plants.torch(width, height);
            case FLAME -> Plants.flame(width, height, column, sheet.columns());
            case SHORT_GRASS -> Plants.grass(width, height, seed, column < 4 ? Ramp.GRASS : Ramp.DRY_GRASS, 5, false);
            case TALL_GRASS -> Plants.grass(width, height, seed, Ramp.GRASS, 13, column == 2);
            case GOLDEN_GRASS -> Plants.grass(width, height, seed, Ramp.DRY_GRASS, 12, true);
            case FERN -> Plants.fern(width, height, seed);
            case WHITE_FLOWERS -> Plants.daisies(width, height, seed, 0xfffbee, 0xc9d3d6, 0xf3c33c);
            case YELLOW_FLOWERS -> Plants.daisies(width, height, seed, 0xffdb4a, 0xd99a26, 0xa86420);
            case PINK_FLOWERS -> Plants.daisies(width, height, seed, 0xf6a8c6, 0xc46a98, 0xfff0b8);
            case VIOLET_FLOWERS -> Plants.spikes(width, height, seed, VIOLET);
            case MUSHROOMS -> Plants.mushrooms(width, height, seed);
            case REEDS -> Plants.reeds(width, height, seed);
            case LILY_PAD -> Plants.lilyPad(width, height, seed, column == 1);
            case LITTER -> Plants.litter(width, height, seed);
            case PLAYER_1, PLAYER_2, PLAYER_3, PLAYER_4 ->
                    Figures.player(sheet.ordinal() - SpriteSheet.PLAYER_1.ordinal(), row, column);
            case BUTTERFLY -> Figures.butterfly(row, column);
            case LEAF -> Figures.leaf(row, column);
            case GROUND_GRASS -> Grounds.grass(seed, Ramp.GRASS, 0.42);
            case GROUND_MEADOW -> Grounds.grass(seed,
                    new Ramp(0x4c7038, 0x658640, 0x829a46, 0x9fae4e, 0xbcc05c, 0xd8d277), 0.42);
            case GROUND_FOREST -> Grounds.forest(seed);
            case GROUND_EARTH -> Grounds.earth(seed);
            case GROUND_SHORE -> Grounds.shore(seed);
            case GROUND_WATER -> Grounds.waterBed(seed);
            case THORNLING -> Creatures.thornling(column, row == 1);
            case SPORELING -> Creatures.sporeling(column, row == 1);
            case SWORD -> Weapons.sword();
            case BOW -> Weapons.bow();
            case STAFF -> Weapons.staff();
            case ARROW -> Weapons.arrow();
            case POWER_ARROW -> Weapons.powerArrow(column);
            case SPARK -> Weapons.orb(width, height, column, 0x3aa0ff, 0x9fe4ff, 0xffffff);
            case FIREBALL -> Weapons.fireball(width, height, column);
            case SPORE -> Weapons.orb(width, height, column, 0xa01c7c, 0xff5cc8, 0xffe0f4);
            case SLASH -> Weapons.slash(width, column);
            case SPIKES -> Furnishings.spikes(width, column);
            case GATE -> Furnishings.gate(width, height, column);
            case CHEST -> Furnishings.chest(width, height, column == 1);
            case RUNE -> Furnishings.rune(width, height, seed, column == 1);
            case RUNE_GLOW -> Furnishings.runeGlow(column);
            case PORTAL -> Furnishings.portal(width, height);
            case PORTAL_GLOW -> Furnishings.portalGlow(width, height, column, sheet.columns());
            case FORGE -> Buildings.draw("forge", width, height, column);
            case ALCHEMIST -> Buildings.draw("alchemist", width, height, column);
            case STORAGE -> Buildings.draw("storage", width, height, column);
            case TRAINING -> Buildings.draw("training", width, height, column);
            case TRADER -> Buildings.draw("trader", width, height, column);
            case ICONS -> Buildings.icon(width, column);
            case MAP_TERRAIN -> Maps.terrain(width, column);
            case MAP_EDGE -> Maps.edge(width, height, column);
            case MAP_DECOR -> Maps.decor(width, column, row);
            case MAP_NODE -> Maps.node(width, column, row);
            case MAP_NODE_SMALL -> Maps.smallNode(width, column, row);
            case MAP_BASE -> Maps.base(width, height);
            case MAP_SELECTION -> Maps.selection(width);
            case MAP_PING -> Maps.ping(width, height);
            case MAP_FLAG -> Maps.flag(width, height);
        };
    }
}
