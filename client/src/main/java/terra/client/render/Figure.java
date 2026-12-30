package terra.client.render;

import terra.shared.entity.Direction;

/** Zu zeichnende Spielfigur. x und y sind die Mitte der Füße in ganzen Pixeln, der Platz bestimmt die Farbe. */
public record Figure(int x, int y, Direction facing, boolean moving, int slot, String name) {
    public static final int HEIGHT = PlaceholderArt.PLAYER_HEIGHT;
}
