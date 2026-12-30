package terra.client.core;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input.Keys;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Matrix4;

import terra.client.net.GameClient;
import terra.client.net.Prediction;
import terra.client.render.CameraView;
import terra.client.render.Figure;
import terra.client.render.PixelScreen;
import terra.client.render.PixelViewport;
import terra.client.render.WorldRenderer;
import terra.client.ui.MainMenu;
import terra.client.ui.Overlay;
import terra.client.ui.Texts;
import terra.shared.core.FixedTimestep;
import terra.shared.core.GameConstants;
import terra.shared.data.GameData;
import terra.shared.entity.PlayerState;
import terra.shared.net.Connection;
import terra.shared.net.MessageCodec;
import terra.shared.net.PlayerNames;
import terra.shared.net.ServerAddress;
import terra.shared.net.SimulatedConnection;
import terra.shared.world.TileMap;

/** Wechselt zwischen Startmenü und laufendem Spiel und zeichnet beides. */
final class TerraGame extends ApplicationAdapter {
    static final String TITLE = "Terra";
    static final int WINDOW_WIDTH = PixelViewport.WIDTH * 2;
    static final int WINDOW_HEIGHT = PixelViewport.HEIGHT * 2;
    private static final int MAX_TICKS_PER_FRAME = 10;
    /** So lange darf die Suche nach dem UDP-Weg dauern, bevor ein Hinweis erscheint. */
    private static final float UDP_HINT_SECONDS = 3;

    private final LaunchOptions options;
    private final Matrix4 projection = new Matrix4();
    private GameData data;
    private FixedTimestep timestep;
    private GameSession session;
    private MainMenu menu;
    private SpriteBatch batch;
    private PixelScreen screen;
    private Overlay overlay;
    private Texts texts;
    private WorldRenderer world;
    private long lastFrame;
    private float secondsOverTcp;
    private boolean debug;

    TerraGame(LaunchOptions options) {
        this.options = options;
    }

    @Override
    public void create() {
        data = GameData.load();
        texts = new Texts();
        batch = new SpriteBatch();
        screen = new PixelScreen();
        overlay = new Overlay();
        menu = new MainMenu(options.name(), options.address().toString());
        Gdx.input.setInputProcessor(new MenuInput(menu, this::activateMenu));
        switch (options.mode()) {
            case MENU -> {
                // Das Menü ist schon bereit.
            }
            case SINGLE -> start(GameSession.single(data, options.name(), options.seed()));
            case HOST -> host(options.name());
            case JOIN -> start(GameSession.join(data, options.name(), options.address()));
        }
    }

    @Override
    public void render() {
        handleKeys();
        if (session != null) {
            tickSession();
        }
        screen.begin();
        if (session != null && session.client().map() != null) {
            drawWorld();
        }
        drawOverlay();
        screen.end();
        screen.drawToWindow(batch);
    }

    @Override
    public void dispose() {
        stop();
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

    private void activateMenu() {
        menu.showMessage("");
        if (menu.selected().isField()) {
            menu.move(1);
            return;
        }
        if (!PlayerNames.isValid(menu.name())) {
            menu.showMessage(texts.get("menu.invalid_name"));
            return;
        }
        switch (menu.selected()) {
            case SINGLE -> start(GameSession.single(data, menu.name(), options.seed()));
            case HOST -> host(menu.name());
            case JOIN -> join();
            case NAME, ADDRESS -> throw new IllegalStateException("Felder sind oben schon behandelt");
        }
    }

    private void host(String name) {
        try {
            start(GameSession.host(data, name, options.seed(), options.port()));
        } catch (IOException e) {
            Gdx.app.error(TITLE, "Hosten nicht möglich", e);
            menu.showMessage(texts.get("menu.port_in_use", Integer.toString(options.port())));
        }
    }

    private void join() {
        ServerAddress address;
        try {
            address = ServerAddress.parse(menu.address());
        } catch (IllegalArgumentException e) {
            menu.showMessage(texts.get("menu.invalid_address"));
            return;
        }
        start(GameSession.join(data, menu.name(), address));
    }

    private void start(GameSession newSession) {
        session = newSession;
        timestep = new FixedTimestep(GameConstants.TICK_NANOS, MAX_TICKS_PER_FRAME);
        lastFrame = System.nanoTime();
        secondsOverTcp = 0;
        Gdx.input.setInputProcessor(null);
    }

    /** Beendet das laufende Spiel und kehrt ins Menü zurück. */
    private void stop() {
        if (session != null) {
            session.close();
            session = null;
        }
        if (world != null) {
            world.dispose();
            world = null;
        }
    }

    private void tickSession() {
        long now = System.nanoTime();
        int due = timestep.advance(now - lastFrame);
        lastFrame = now;
        for (int i = 0; i < due; i++) {
            session.client().tick(KeyboardInput.movementButtons());
        }
        boolean overTcp = session.client().link().path() == Connection.Path.TCP;
        secondsOverTcp = overTcp ? secondsOverTcp + Gdx.graphics.getDeltaTime() : 0;
    }

    private void handleKeys() {
        if (Gdx.input.isKeyJustPressed(Keys.F11)) {
            if (Gdx.graphics.isFullscreen()) {
                Gdx.graphics.setWindowedMode(WINDOW_WIDTH, WINDOW_HEIGHT);
            } else {
                Gdx.graphics.setFullscreenMode(Gdx.graphics.getDisplayMode());
            }
        }
        if (session == null) {
            return;
        }
        if (Gdx.input.isKeyJustPressed(Keys.F3)) {
            debug = !debug;
        }
        if (Gdx.input.isKeyJustPressed(Keys.F4)) {
            session.nextSimulatedConditions();
            debug = true;
        }
        if (Gdx.input.isKeyJustPressed(Keys.ESCAPE)) {
            stop();
            Gdx.input.setInputProcessor(new MenuInput(menu, this::activateMenu));
        }
    }

    private void drawWorld() {
        GameClient client = session.client();
        TileMap map = client.map();
        if (world == null) {
            world = new WorldRenderer(map);
        }
        // Figur und Kamera runden dieselbe Position, sonst zittert die Figur gegen den Hintergrund.
        Prediction own = client.prediction();
        float alpha = timestep.alpha();
        int x = Math.round(own.renderX(alpha));
        int y = Math.round(own.renderY(alpha));
        List<Figure> figures = new ArrayList<>();
        for (GameClient.RemotePlayer other : client.others(alpha)) {
            PlayerState state = other.state();
            figures.add(new Figure(Math.round(state.x()), Math.round(state.y()), state.facing(), state.moving(),
                    other.info().slot(), other.info().name()));
        }
        if (client.self() != null) {
            figures.add(new Figure(x, y, own.state().facing(), own.state().moving(),
                    client.self().slot(), client.self().name()));
        }
        CameraView camera = CameraView.follow(x, y, map.pixelWidth(), map.pixelHeight());
        batch.setProjectionMatrix(projection.setToOrtho2D(camera.left(), camera.bottom(),
                PixelViewport.WIDTH, PixelViewport.HEIGHT));
        batch.begin();
        world.render(batch, camera, figures, Gdx.graphics.getDeltaTime());
        if (figures.size() > 1) {
            figures.forEach(figure -> overlay.drawName(batch, figure.name(), figure.x(), figure.y() + Figure.HEIGHT));
        }
        batch.end();
    }

    private void drawOverlay() {
        batch.setProjectionMatrix(projection.setToOrtho2D(0, 0, PixelViewport.WIDTH, PixelViewport.HEIGHT));
        batch.begin();
        if (session == null) {
            menu.draw(overlay, batch, texts);
        } else {
            drawSessionOverlay(session.client());
        }
        batch.end();
    }

    private void drawSessionOverlay(GameClient client) {
        switch (client.status()) {
            case CONNECTING -> overlay.drawCenter(batch, texts.get("status.connecting"), texts.get("hint.back"));
            case PLAYING -> {
                overlay.drawBottom(batch, secondsOverTcp > UDP_HINT_SECONDS
                        ? texts.get("hint.tcp_only") : texts.get("hint.controls"));
                List<String> lines = new ArrayList<>();
                if (session.inviteAddress() != null) {
                    lines.add(texts.get("status.hosting", session.inviteAddress(), client.playerCount(),
                            MessageCodec.MAX_PLAYERS));
                }
                if (debug) {
                    addDebugLines(lines, client);
                }
                overlay.drawTopLeft(batch, lines.toArray(String[]::new));
            }
            case FAILED -> overlay.drawCenter(batch,
                    texts.get("failure." + client.failure().name().toLowerCase(Locale.ROOT)),
                    texts.get("hint.back"));
        }
    }

    private void addDebugLines(List<String> lines, GameClient client) {
        Prediction own = client.prediction();
        int x = (int) own.state().x();
        int y = (int) own.state().y();
        Connection.Link link = client.link();
        SimulatedConnection.Conditions simulated = session.simulatedConditions();
        lines.add(texts.get("debug.fps", Gdx.graphics.getFramesPerSecond()));
        lines.add(texts.get("debug.position", x, y, x / GameConstants.TILE_SIZE, y / GameConstants.TILE_SIZE));
        lines.add(texts.get("debug.server", Integer.toString(client.lastServerTick()), own.corrections()));
        lines.add(texts.get("debug.link", texts.get("link." + link.path().name().toLowerCase(Locale.ROOT)),
                link.pingMillis(), client.playerCount()));
        lines.add(texts.get("debug.simulation", simulated.pingMillis(), simulated.jitterMillis(),
                simulated.lossPercent()));
        lines.add(texts.get("debug.seed", Long.toString(client.worldSeed())));
    }
}
