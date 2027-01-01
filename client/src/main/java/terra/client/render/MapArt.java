package terra.client.render;

import java.util.List;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Disposable;

import terra.shared.base.Resource;

/** Bilder der Weltkarte und Symbole der Anzeigen. Immer in Originalgröße gezeichnet, damit die Pixel bei jedem Maßstab scharf bleiben. */
public final class MapArt implements Disposable {
    /** Biome in der Reihenfolge, in der sie in den Bilddateien stehen. */
    public static final List<String> BIOMES = List.of("forest", "cave", "desert", "ice", "volcano", "shadow");
    public static final int EDGE_WIDTH = SpriteSheet.MAP_EDGE.frameWidth();
    /** Spalten der Symbole, davor stehen die Rohstoffe in der Reihenfolge von {@link Resource}. */
    public static final int ICON_GOLD = 4;
    public static final int ICON_POTION = 5;
    private static final int TILE = SpriteSheet.MAP_TERRAIN.frameWidth();

    private final SpriteAtlas atlas = SpriteAtlas.ofMap();

    /**
     * Füllt ein Rechteck mit der Landschaft eines Bioms.
     *
     * @param originX Lage des Musters im Bild, damit es beim Verschieben mitwandert
     */
    public void fillTerrain(Batch batch, int biome, int left, int bottom, int right, int top, int originX, int originY) {
        fill(batch, atlas.get(SpriteSheet.MAP_TERRAIN, biome, 0), left, bottom, right, top, originX, originY);
    }

    /** Ausgefranster Übergang, der bei {@code right} an die Landschaft des Bioms anschließt. */
    public void drawEdge(Batch batch, int biome, int right, int bottom, int top, int originY) {
        fill(batch, atlas.get(SpriteSheet.MAP_EDGE, biome, 0), right - EDGE_WIDTH, bottom, right, top,
                right - EDGE_WIDTH, originY);
    }

    private void fill(Batch batch, TextureRegion region, int left, int bottom, int right, int top, int originX,
                      int originY) {
        int width = region.getRegionWidth();
        for (int y = bottom - Math.floorMod(bottom - originY, TILE); y < top; y += TILE) {
            for (int x = left - Math.floorMod(left - originX, width); x < right; x += width) {
                int fromX = Math.max(x, left);
                int fromY = Math.max(y, bottom);
                int toX = Math.min(x + width, right);
                int toY = Math.min(y + TILE, top);
                // In der Textur zählt y von oben.
                batch.draw(atlas.texture(), fromX, fromY, region.getRegionX() + fromX - x,
                        region.getRegionY() + y + TILE - toY, toX - fromX, toY - fromY);
            }
        }
    }

    /** Zeichnet ein Bild mit der Mitte seines unteren Randes an dieser Stelle. */
    public void drawStanding(Batch batch, SpriteSheet sheet, int column, int row, int x, int y) {
        batch.draw(atlas.get(sheet, column, row), x - sheet.frameWidth() / 2, y);
    }

    public void drawCentered(Batch batch, SpriteSheet sheet, int column, int row, int x, int y) {
        batch.draw(atlas.get(sheet, column, row), x - sheet.frameWidth() / 2, y - sheet.frameHeight() / 2);
    }

    public static int iconOf(Resource resource) {
        return resource.ordinal();
    }

    /** Symbol für Gold, Tränke oder einen Rohstoff, linke untere Ecke. */
    public void drawIcon(Batch batch, int icon, int x, int y) {
        batch.draw(atlas.get(SpriteSheet.ICONS, icon, 0), x, y);
    }

    public void drawTinted(Batch batch, SpriteSheet sheet, int x, int y, Color color) {
        batch.setColor(color);
        drawStanding(batch, sheet, 0, 0, x, y);
        batch.setColor(Color.WHITE);
    }

    @Override
    public void dispose() {
        atlas.dispose();
    }
}
