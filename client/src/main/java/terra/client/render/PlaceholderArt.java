package terra.client.render;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;

import terra.shared.core.SplitMix64;
import terra.shared.entity.Direction;

/** Per Code gezeichnete Ersatzgrafiken für fehlende Dateien. Maße siehe assets/ASSETS.md. */
final class PlaceholderArt {
    static final int TILE = 16;
    static final int GROUND_VARIANTS = 4;
    static final int WATER_FRAMES = 2;
    static final int TREE_WIDTH = 48;
    static final int TREE_HEIGHT = 64;
    static final int PLAYER_WIDTH = 16;
    static final int PLAYER_HEIGHT = 24;
    static final int PLAYER_FRAMES = 4;

    /** Farbe je Spielerplatz: Rot, Blau, Gelb, Violett. */
    private static final int[] SHIRT = {0xc8453aff, 0x2f6fc4ff, 0xd9a520ff, 0x8a4bbdff};
    private static final int[] SHIRT_LIGHT = {0xe2694fff, 0x5b9ae6ff, 0xf3cb55ff, 0xb079deff};

    private static final int OUTLINE = 0x17382fff;
    private static final int SHADOW = 0x12304066;

    private PlaceholderArt() {
    }

    static Pixmap grass() {
        return ground(11, 0x5f9c3fff, 0x6caa47ff, 0x528b3aff);
    }

    static Pixmap path() {
        return ground(12, 0xb99a5fff, 0xc6a96dff, 0xa88a53ff);
    }

    static Pixmap water() {
        Pixmap pixmap = empty(TILE * WATER_FRAMES, TILE);
        fill(pixmap, 0x2f7f93ff, 0, 0, TILE * WATER_FRAMES, TILE);
        for (int frame = 0; frame < WATER_FRAMES; frame++) {
            int shift = frame * 3;
            fill(pixmap, 0x58a9b4ff, frame * TILE + 2 + shift, 4, 5, 1);
            fill(pixmap, 0x58a9b4ff, frame * TILE + 7 - shift, 11, 4, 1);
        }
        return pixmap;
    }

    static Pixmap rock() {
        Pixmap pixmap = empty(TILE, TILE);
        ellipse(pixmap, SHADOW, 8, 12, 8, 4);
        ellipse(pixmap, OUTLINE, 8, 8, 8, 7);
        ellipse(pixmap, 0x75807dff, 8, 8, 7, 6);
        ellipse(pixmap, 0x9aa39aff, 7, 6, 4, 3);
        return pixmap;
    }

    static Pixmap bush() {
        Pixmap pixmap = empty(TILE, TILE);
        ellipse(pixmap, SHADOW, 8, 13, 8, 3);
        ellipse(pixmap, OUTLINE, 8, 8, 8, 7);
        ellipse(pixmap, 0x2f6b38ff, 8, 8, 7, 6);
        leaves(pixmap, new SplitMix64(21), 8, 7, 6, 5, 16, 0x43863fff, 0x5fa349ff);
        return pixmap;
    }

    static Pixmap tree() {
        Pixmap pixmap = empty(TREE_WIDTH, TREE_HEIGHT);
        ellipse(pixmap, SHADOW, 24, 59, 14, 4);
        fill(pixmap, OUTLINE, 19, 36, 10, 24);
        fill(pixmap, 0x6b4a34ff, 20, 36, 8, 23);
        fill(pixmap, 0x86603fff, 21, 36, 2, 23);
        ellipse(pixmap, OUTLINE, 24, 23, 23, 22);
        ellipse(pixmap, 0x24583aff, 24, 23, 22, 21);
        SplitMix64 random = new SplitMix64(31);
        leaves(pixmap, random, 24, 23, 19, 18, 70, 0x2f6b38ff, 0x3b7c3cff);
        leaves(pixmap, random, 20, 17, 14, 12, 45, 0x4f9443ff, 0x74b04fff);
        return pixmap;
    }

    /** Spalten: Laufphasen. Zeilen: Blickrichtungen in der Reihenfolge von {@link Direction}. */
    static Pixmap player(int slot) {
        Pixmap pixmap = empty(PLAYER_WIDTH * PLAYER_FRAMES, PLAYER_HEIGHT * Direction.values().length);
        for (Direction direction : Direction.values()) {
            for (int frame = 0; frame < PLAYER_FRAMES; frame++) {
                drawPlayer(pixmap, frame * PLAYER_WIDTH, direction.ordinal() * PLAYER_HEIGHT, direction, frame, slot);
            }
        }
        return pixmap;
    }

    private static void drawPlayer(Pixmap pixmap, int left, int top, Direction direction, int frame,
                                   int slot) {
        int leftLeg = frame == 1 ? 2 : 0;
        int rightLeg = frame == 3 ? 2 : 0;
        int bob = frame % 2;
        ellipse(pixmap, SHADOW, left + 8, top + 21, 6, 2);
        fill(pixmap, OUTLINE, left + 4, top + 16, 4, 6 - leftLeg);
        fill(pixmap, OUTLINE, left + 8, top + 16, 4, 6 - rightLeg);
        fill(pixmap, 0x5b4636ff, left + 5, top + 16, 2, 5 - leftLeg);
        fill(pixmap, 0x5b4636ff, left + 9, top + 16, 2, 5 - rightLeg);
        fill(pixmap, OUTLINE, left + 2, top + 9 + bob, 12, 8);
        fill(pixmap, SHIRT[slot], left + 3, top + 10 + bob, 10, 6);
        fill(pixmap, SHIRT_LIGHT[slot], left + 4, top + 10 + bob, 8, 2);
        fill(pixmap, OUTLINE, left + 3, top + 1 + bob, 10, 9);
        fill(pixmap, 0xf0c39aff, left + 4, top + 2 + bob, 8, 7);
        fill(pixmap, 0x6b4128ff, left + 4, top + 2 + bob, 8, direction == Direction.UP ? 6 : 2);
        int eyeRow = top + 6 + bob;
        switch (direction) {
            case DOWN -> {
                fill(pixmap, OUTLINE, left + 5, eyeRow, 1, 2);
                fill(pixmap, OUTLINE, left + 10, eyeRow, 1, 2);
            }
            case LEFT -> {
                fill(pixmap, OUTLINE, left + 5, eyeRow, 1, 2);
                fill(pixmap, 0x6b4128ff, left + 9, top + 2 + bob, 3, 5);
            }
            case RIGHT -> {
                fill(pixmap, OUTLINE, left + 10, eyeRow, 1, 2);
                fill(pixmap, 0x6b4128ff, left + 4, top + 2 + bob, 3, 5);
            }
            case UP -> {
                // Von hinten sind keine Augen zu sehen.
            }
        }
    }

    private static Pixmap ground(long seed, int base, int light, int dark) {
        Pixmap pixmap = empty(TILE * GROUND_VARIANTS, TILE);
        fill(pixmap, base, 0, 0, TILE * GROUND_VARIANTS, TILE);
        SplitMix64 random = new SplitMix64(seed);
        for (int variant = 0; variant < GROUND_VARIANTS; variant++) {
            for (int i = 0; i < 9; i++) {
                int x = variant * TILE + random.nextInt(TILE - 1);
                fill(pixmap, i % 2 == 0 ? light : dark, x, random.nextInt(TILE - 1), 1, 2);
            }
        }
        return pixmap;
    }

    private static void leaves(Pixmap pixmap, SplitMix64 random, int centerX, int centerY,
                               int radiusX, int radiusY, int count, int dark, int light) {
        for (int i = 0; i < count; i++) {
            int dx = random.nextInt(-radiusX, radiusX);
            int dy = random.nextInt(-radiusY, radiusY);
            if (insideEllipse(dx, dy, radiusX, radiusY)) {
                fill(pixmap, i % 3 == 0 ? light : dark, centerX + dx - 1, centerY + dy, 3, 1);
                fill(pixmap, i % 3 == 0 ? light : dark, centerX + dx, centerY + dy - 1, 1, 1);
            }
        }
    }

    private static Pixmap empty(int width, int height) {
        Pixmap pixmap = new Pixmap(width, height, Pixmap.Format.RGBA8888);
        pixmap.setBlending(Pixmap.Blending.None);
        pixmap.setColor(Color.CLEAR);
        pixmap.fill();
        return pixmap;
    }

    private static void fill(Pixmap pixmap, int color, int x, int y, int width, int height) {
        pixmap.setColor(color);
        pixmap.fillRectangle(x, y, width, height);
    }

    private static void ellipse(Pixmap pixmap, int color, int centerX, int centerY, int radiusX, int radiusY) {
        for (int dy = -radiusY; dy <= radiusY; dy++) {
            for (int dx = -radiusX; dx <= radiusX; dx++) {
                if (insideEllipse(dx, dy, radiusX, radiusY)) {
                    pixmap.drawPixel(centerX + dx, centerY + dy, color);
                }
            }
        }
    }

    private static boolean insideEllipse(int dx, int dy, int radiusX, int radiusY) {
        return dx * dx * radiusY * radiusY + dy * dy * radiusX * radiusX <= radiusX * radiusX * radiusY * radiusY;
    }
}
