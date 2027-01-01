package terra.client.render;

/**
 * Unbewegtes Ding in der Landschaft. x ist die Mitte, y der Fußpunkt in Pixeln.
 *
 * @param sway    Ausschlag der Spitze im Wind in Pixeln
 * @param flutter Unruhe der Blätter in Pixeln
 * @param solid   steht auf einem festen Tile, wirft Schatten und ist in jeder Grafikstufe zu sehen
 * @param rank    0 bis 1: Kleinpflanzen mit hohem Rang entfallen in niedrigen Grafikstufen zuerst
 */
record Prop(SpriteSheet sheet, int variant, int x, int y, float sway, float flutter, boolean solid, float rank) {
    int left() {
        return x - sheet.frameWidth() / 2;
    }

    boolean isTree() {
        return sheet.ordinal() <= SpriteSheet.PINE.ordinal();
    }
}
