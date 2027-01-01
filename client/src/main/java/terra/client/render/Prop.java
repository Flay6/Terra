package terra.client.render;

/**
 * Unbewegtes Ding in der Landschaft. x ist die Mitte, y der Fußpunkt in Pixeln.
 *
 * @param sway    Ausschlag der Spitze im Wind in Pixeln
 * @param flutter Unruhe der Blätter in Pixeln
 * @param solid   steht auf einem festen Tile, wirft Schatten und ist in jeder Grafikstufe zu sehen
 * @param rank    0 bis 1: Kleinpflanzen mit hohem Rang entfallen in niedrigen Grafikstufen zuerst
 * @param shining leuchtet von selbst und beleuchtet die Umgebung
 */
record Prop(SpriteSheet sheet, int variant, int x, int y, float sway, float flutter, boolean solid, float rank,
            boolean shining) {
    int left() {
        return x - sheet.frameWidth() / 2;
    }

    /** Hoch genug, um eine Figur dahinter ganz zu verdecken. */
    boolean isCovering() {
        return isTree() || sheet.isBuilding();
    }

    boolean isTree() {
        return sheet.ordinal() <= SpriteSheet.PINE.ordinal();
    }
}
