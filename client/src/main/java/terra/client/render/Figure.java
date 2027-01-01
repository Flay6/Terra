package terra.client.render;

/**
 * Zu zeichnende Spielfigur oder ein Gegner. x und y sind die Mitte der Füße in ganzen Pixeln.
 *
 * @param column Animationsphase im Sprite-Bogen
 * @param row    Ansicht im Sprite-Bogen
 * @param turn   Drehung um die Mitte in Grad, für Ausweichrolle und Liegen
 * @param flash  0 bis 1, weißes Aufblitzen nach einem Treffer
 * @param held   Waffe in der Hand oder {@code null}
 */
public record Figure(int x, int y, SpriteSheet sheet, int column, int row, float turn, float flash, Held held) {
    /**
     * @param reach  Abstand der Bildmitte von der Hand in Pixeln
     * @param behind hinter der Figur zeichnen
     */
    public record Held(SpriteSheet weapon, float degrees, float reach, boolean behind) {
    }

    public static final int HEIGHT = SpriteSheet.PLAYER_1.frameHeight() - 4;
    static final int WIDTH = 32;
    /** Abstand der Füße zum unteren Bildrand. */
    static final int FOOT_OFFSET = 4;
    static final int HAND_HEIGHT = 9;

    int width() {
        return sheet.frameWidth();
    }

    float centerY() {
        return y - FOOT_OFFSET + sheet.frameHeight() / 2f;
    }
}
