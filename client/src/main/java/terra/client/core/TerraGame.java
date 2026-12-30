package terra.client.core;

import java.util.Locale;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input.Keys;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Matrix4;

import terra.client.net.GameClient;
import terra.client.net.Prediction;
import terra.client.render.CameraView;
import terra.client.render.PixelScreen;
import terra.client.render.PixelViewport;
import terra.client.render.WorldRenderer;
import terra.client.ui.Overlay;
import terra.client.ui.Texts;
import terra.server.core.LocalServer;
import terra.shared.core.FixedTimestep;
import terra.shared.core.GameConstants;
import terra.shared.data.GameData;
import terra.shared.world.TileMap;

/** Singleplayer: startet den lokalen Server, verbindet sich damit und zeichnet das Spiel. */
final class TerraGame extends ApplicationAdapter {
    static final int WINDOW_WIDTH = PixelViewport.WIDTH * 2;
    static final int WINDOW_HEIGHT = PixelViewport.HEIGHT * 2;
    private static final int MAX_TICKS_PER_FRAME = 10;

    private final long worldSeed;
    private final FixedTimestep timestep = new FixedTimestep(GameConstants.TICK_NANOS, MAX_TICKS_PER_FRAME);
    private final Matrix4 projection = new Matrix4();
    private LocalServer server;
    private GameClient client;
    private SpriteBatch batch;
    private PixelScreen screen;
    private Overlay overlay;
    private Texts texts;
    private WorldRenderer world;
    private long lastFrame;
    private boolean debug;

    TerraGame(long worldSeed) {
        this.worldSeed = worldSeed;
    }

    @Override
    public void create() {
        GameData data = GameData.load();
        texts = new Texts();
        batch = new SpriteBatch();
        screen = new PixelScreen();
        overlay = new Overlay();
        server = LocalServer.start(worldSeed, data);
        client = new GameClient(server.connect(), data);
        lastFrame = System.nanoTime();
    }

    @Override
    public void render() {
        handleKeys();
        long now = System.nanoTime();
        int due = timestep.advance(now - lastFrame);
        lastFrame = now;
        for (int i = 0; i < due; i++) {
            client.tick(KeyboardInput.movementButtons());
        }

        screen.begin();
        if (client.map() != null) {
            drawWorld();
        }
        drawOverlay();
        screen.end();
        screen.drawToWindow(batch);
    }

    @Override
    public void dispose() {
        if (client != null) {
            client.close();
        }
        if (server != null) {
            server.close();
        }
        if (world != null) {
            world.dispose();
        }
        if (overlay != null) {
            overlay.dispose();
        }
        if (screen != null) {
            screen.dispose();
        }
        if (batch != null) {
            batch.dispose();
        }
    }

    private void handleKeys() {
        if (Gdx.input.isKeyJustPressed(Keys.ESCAPE)) {
            Gdx.app.exit();
        }
        if (Gdx.input.isKeyJustPressed(Keys.F3)) {
            debug = !debug;
        }
        if (Gdx.input.isKeyJustPressed(Keys.F11)) {
            if (Gdx.graphics.isFullscreen()) {
                Gdx.graphics.setWindowedMode(WINDOW_WIDTH, WINDOW_HEIGHT);
            } else {
                Gdx.graphics.setFullscreenMode(Gdx.graphics.getDisplayMode());
            }
        }
    }

    private void drawWorld() {
        TileMap map = client.map();
        if (world == null) {
            world = new WorldRenderer(map);
        }
        // Figur und Kamera runden dieselbe Position, sonst zittert die Figur gegen den Hintergrund.
        Prediction own = client.prediction();
        float alpha = timestep.alpha();
        int x = Math.round(own.renderX(alpha));
        int y = Math.round(own.renderY(alpha));
        CameraView camera = CameraView.follow(x, y, map.pixelWidth(), map.pixelHeight());
        batch.setProjectionMatrix(projection.setToOrtho2D(camera.left(), camera.bottom(),
                PixelViewport.WIDTH, PixelViewport.HEIGHT));
        batch.begin();
        world.render(batch, camera, own.state(), x, y, Gdx.graphics.getDeltaTime());
        batch.end();
    }

    private void drawOverlay() {
        batch.setProjectionMatrix(projection.setToOrtho2D(0, 0, PixelViewport.WIDTH, PixelViewport.HEIGHT));
        batch.begin();
        switch (client.status()) {
            case CONNECTING -> overlay.drawCenter(batch, texts.get("status.connecting"));
            case PLAYING -> {
                overlay.drawBottom(batch, texts.get("hint.controls"));
                if (debug) {
                    drawDebug();
                }
            }
            case FAILED -> overlay.drawCenter(batch,
                    texts.get("failure." + client.failure().name().toLowerCase(Locale.ROOT)),
                    texts.get("hint.quit"));
        }
        batch.end();
    }

    private void drawDebug() {
        Prediction own = client.prediction();
        int x = (int) own.state().x();
        int y = (int) own.state().y();
        overlay.drawTopLeft(batch,
                texts.get("debug.fps", Gdx.graphics.getFramesPerSecond()),
                texts.get("debug.position", x, y, x / GameConstants.TILE_SIZE, y / GameConstants.TILE_SIZE),
                texts.get("debug.server", Integer.toString(client.lastServerTick()), own.corrections()),
                texts.get("debug.seed", Long.toString(client.worldSeed())));
    }
}
