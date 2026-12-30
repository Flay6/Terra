package terra.client.render;

import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Disposable;

import terra.shared.core.GameConstants;
import terra.shared.core.SplitMix64;
import terra.shared.entity.PlayerState;
import terra.shared.world.TileMap;
import terra.shared.world.TileType;

/** Zeichnet den sichtbaren Teil der Karte und die Figur, von hinten nach vorne. */
public final class WorldRenderer implements Disposable {
    private static final int TILE = GameConstants.TILE_SIZE;
    private static final float WALK_FRAME_SECONDS = 0.12f;
    private static final float WATER_FRAME_SECONDS = 0.6f;
    private static final float COVERING_TREE_ALPHA = 0.45f;
    /** Abstand der Füße zum unteren Bildrand der Figur. */
    private static final int PLAYER_FOOT_OFFSET = 4;

    private final TileMap map;
    private final SpriteLoader sprites = new SpriteLoader();
    private final TextureRegion[] grass;
    private final TextureRegion[] path;
    private final TextureRegion[] water;
    private final TextureRegion rock;
    private final TextureRegion bush;
    private final TextureRegion tree;
    private final TextureRegion[][] player;
    private float time;

    public WorldRenderer(TileMap map) {
        this.map = map;
        grass = sprites.sheet("sprites/grass.png", TILE, TILE, PlaceholderArt::grass)[0];
        path = sprites.sheet("sprites/path.png", TILE, TILE, PlaceholderArt::path)[0];
        water = sprites.sheet("sprites/water.png", TILE, TILE, PlaceholderArt::water)[0];
        rock = sprites.sheet("sprites/rock.png", TILE, TILE, PlaceholderArt::rock)[0][0];
        bush = sprites.sheet("sprites/bush.png", TILE, TILE, PlaceholderArt::bush)[0][0];
        tree = sprites.sheet("sprites/tree.png", PlaceholderArt.TREE_WIDTH, PlaceholderArt.TREE_HEIGHT,
                PlaceholderArt::tree)[0][0];
        player = sprites.sheet("sprites/player.png", PlaceholderArt.PLAYER_WIDTH, PlaceholderArt.PLAYER_HEIGHT,
                PlaceholderArt::player);
    }

    /** Die Projektion des Batches muss bereits auf {@code camera} stehen. */
    public void render(Batch batch, CameraView camera, PlayerState state, int playerX, int playerY, float delta) {
        time += delta;
        drawGround(batch, camera);
        drawObjects(batch, camera, state, playerX, playerY);
    }

    private void drawGround(Batch batch, CameraView camera) {
        int firstX = Math.max(0, Math.floorDiv(camera.left(), TILE));
        int firstY = Math.max(0, Math.floorDiv(camera.bottom(), TILE));
        int lastX = Math.min(map.width() - 1, (camera.left() + PixelViewport.WIDTH) / TILE);
        int lastY = Math.min(map.height() - 1, (camera.bottom() + PixelViewport.HEIGHT) / TILE);
        int waterFrame = (int) (time / WATER_FRAME_SECONDS) % water.length;
        for (int y = firstY; y <= lastY; y++) {
            for (int x = firstX; x <= lastX; x++) {
                TextureRegion region = switch (map.get(x, y)) {
                    case WATER -> water[waterFrame];
                    case PATH -> path[variant(x, y, path.length)];
                    case GRASS, ROCK, BUSH, TREE -> grass[variant(x, y, grass.length)];
                };
                batch.draw(region, x * TILE, y * TILE);
            }
        }
    }

    /** Hintere Reihen zuerst. Die Figur kommt vor die erste Reihe, deren Mitte unter ihren Füßen liegt. */
    private void drawObjects(Batch batch, CameraView camera, PlayerState state, int playerX, int playerY) {
        int firstX = Math.max(0, Math.floorDiv(camera.left() - PlaceholderArt.TREE_WIDTH, TILE));
        int lastX = Math.min(map.width() - 1, (camera.left() + PixelViewport.WIDTH + PlaceholderArt.TREE_WIDTH) / TILE);
        int firstY = Math.max(0, Math.floorDiv(camera.bottom() - PlaceholderArt.TREE_HEIGHT, TILE));
        int lastY = Math.min(map.height() - 1, (camera.bottom() + PixelViewport.HEIGHT) / TILE);
        boolean playerDrawn = false;
        for (int y = lastY; y >= firstY; y--) {
            if (!playerDrawn && y * TILE + TILE / 2 < playerY) {
                drawPlayer(batch, state, playerX, playerY);
                playerDrawn = true;
            }
            for (int x = firstX; x <= lastX; x++) {
                TileType type = map.get(x, y);
                switch (type) {
                    case ROCK -> batch.draw(rock, x * TILE, y * TILE);
                    case BUSH -> batch.draw(bush, x * TILE, y * TILE);
                    case TREE -> drawTree(batch, x, y, playerDrawn, playerX, playerY);
                    case GRASS, PATH, WATER -> {
                        // Nur Boden, schon gezeichnet.
                    }
                }
            }
        }
        if (!playerDrawn) {
            drawPlayer(batch, state, playerX, playerY);
        }
    }

    /** Verdeckt die Krone die Figur, wird der Baum durchscheinend. */
    private void drawTree(Batch batch, int tileX, int tileY, boolean inFrontOfPlayer, int playerX, int playerY) {
        int left = tileX * TILE + TILE / 2 - PlaceholderArt.TREE_WIDTH / 2;
        int bottom = tileY * TILE;
        boolean covers = inFrontOfPlayer
                && Math.abs(playerX - (tileX * TILE + TILE / 2))
                        < (PlaceholderArt.TREE_WIDTH + PlaceholderArt.PLAYER_WIDTH) / 2
                && playerY - PLAYER_FOOT_OFFSET < bottom + PlaceholderArt.TREE_HEIGHT;
        batch.setColor(1, 1, 1, covers ? COVERING_TREE_ALPHA : 1);
        batch.draw(tree, left, bottom);
        batch.setColor(1, 1, 1, 1);
    }

    private void drawPlayer(Batch batch, PlayerState state, int x, int y) {
        int frame = state.moving() ? (int) (time / WALK_FRAME_SECONDS) % PlaceholderArt.PLAYER_FRAMES : 0;
        batch.draw(player[state.facing().ordinal()][frame],
                x - PlaceholderArt.PLAYER_WIDTH / 2, y - PLAYER_FOOT_OFFSET);
    }

    private static int variant(int x, int y, int count) {
        return (int) Math.floorMod(SplitMix64.mix(((long) x << 32) | y), (long) count);
    }

    @Override
    public void dispose() {
        sprites.dispose();
    }
}
