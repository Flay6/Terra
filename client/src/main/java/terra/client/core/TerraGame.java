package terra.client.core;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input.Keys;
import com.badlogic.gdx.graphics.Cursor.SystemCursor;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Matrix4;

import terra.client.net.GameClient;
import terra.client.net.Identity;
import terra.client.net.IdentityFile;
import terra.client.net.Prediction;
import terra.client.render.BattleView;
import terra.client.render.CameraView;
import terra.client.render.Effect;
import terra.client.render.GraphicsSettings;
import terra.client.render.LightMoods;
import terra.client.render.MapArt;
import terra.client.render.PixelScreen;
import terra.client.render.PixelViewport;
import terra.client.render.WorldRenderer;
import terra.client.ui.BaseHud;
import terra.client.ui.BasePanel;
import terra.client.ui.DungeonHud;
import terra.client.ui.GraphicsPanel;
import terra.client.ui.Hud;
import terra.client.ui.MainMenu;
import terra.client.ui.Overlay;
import terra.client.ui.Texts;
import terra.client.ui.WorldMapScreen;
import terra.client.ui.WorldMenu;
import terra.server.core.GameServer;
import terra.server.save.SaveException;
import terra.server.save.UnsavedWorld;
import terra.server.save.WorldFolder;
import terra.server.save.Worlds;
import terra.shared.base.BuildingType;
import terra.shared.core.FixedTimestep;
import terra.shared.core.GameConstants;
import terra.shared.data.GameData;
import terra.shared.entity.PlayerInput;
import terra.shared.net.Connection;
import terra.shared.net.Message;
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
    private static final float HELP_SECONDS = 20;
    /** Pixel je Sekunde, mit denen die Tasten die Weltkarte verschieben. */
    private static final float MAP_PAN_SPEED = 320;

    private final LaunchOptions options;
    private final Matrix4 projection = new Matrix4();
    private GameData data;
    private FixedTimestep timestep;
    private GameSession session;
    private MainMenu menu;
    private Worlds worlds;
    /** Auswahl der Welt oder {@code null}, solange das Hauptmenü offen ist. */
    private WorldMenu worldMenu;
    /** Soll die gewählte Welt für Mitspieler offen sein? */
    private boolean hosting;
    /** Kennung dieses Spielers, erst beim ersten Spiel geöffnet. */
    private IdentityFile identityFile;
    private SpriteBatch batch;
    private PixelScreen screen;
    private Overlay overlay;
    private Texts texts;
    private WorldRenderer world;
    /** Ortswechsel, zu dem {@link #world} gehört. */
    private int shownVisit;
    private GraphicsSettings graphics;
    private GraphicsPanel graphicsPanel;
    private LightMoods moods;
    /** Nur beim Start mit --benchmark gesetzt. */
    private Benchmark benchmark;
    private CameraView camera;
    private BattleView view;
    private PlayerControls controls;
    private Hud hud;
    private DungeonHud dungeonHud;
    private BaseHud baseHud;
    private BasePanel basePanel;
    private MapArt mapArt;
    private WorldMapScreen mapScreen;
    private float helpSeconds;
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
        hud = new Hud(data);
        graphics = new GraphicsSettings(options.quality());
        moods = LightMoods.read(Gdx.files.internal("light/moods.json").reader("UTF-8"));
        graphicsPanel = new GraphicsPanel(graphics, moods.placeNames());
        mapArt = new MapArt();
        mapScreen = new WorldMapScreen(data.worldMap(), mapArt);
        basePanel = new BasePanel(data.base(), mapArt, texts);
        worlds = new Worlds(options.home());
        menu = new MainMenu(options.name(), options.address().toString());
        openMainMenu();
        switch (options.mode()) {
            case MENU -> {
                // Das Menü ist schon bereit.
            }
            case SINGLE -> play(options.name(), options.world(), false);
            case HOST -> play(options.name(), options.world(), true);
            case JOIN -> join(options.name(), options.address());
        }
        if (options.benchmark() != null) {
            if (session == null) {
                throw new IllegalStateException("Die Messung konnte nicht starten");
            }
            benchmark = new Benchmark(options.benchmark(), session.client(), data);
        }
    }

    @Override
    public void render() {
        handleKeys();
        if (session != null) {
            tickSession();
        }
        boolean inWorld = session != null && session.client().map() != null;
        if (inWorld) {
            renderWorld();
        }
        screen.begin();
        if (inWorld) {
            world.present();
            drawWorldLabels();
        }
        if (benchmark == null) {
            drawOverlay();
        } else if (inWorld) {
            if (benchmark.step().hasOverlay()) {
                drawOverlay();
            }
            if (benchmark.frameDone(Gdx.graphics.getDeltaTime(), world.spriteCount())) {
                Gdx.app.exit();
            }
        }
        screen.end();
        screen.drawToWindow(batch);
    }

    @Override
    public void dispose() {
        stop();
        if (identityFile != null) {
            identityFile.close();
        }
        if (overlay != null) {
            overlay.dispose();
        }
        if (mapArt != null) {
            mapArt.dispose();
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
            case SINGLE -> openWorldMenu(false, 1);
            case HOST -> openWorldMenu(true, 1);
            case JOIN -> join();
            case NAME, ADDRESS -> throw new IllegalStateException("Felder sind oben schon behandelt");
        }
    }

    private void openMainMenu() {
        worldMenu = null;
        Gdx.input.setInputProcessor(new MenuInput(menu, this::activateMenu, Gdx.app::exit, () -> { }));
    }

    private void openWorldMenu(boolean forHosting, int number) {
        hosting = forHosting;
        worldMenu = new WorldMenu(worlds, number);
        Gdx.input.setInputProcessor(new MenuInput(worldMenu, this::activateWorld, this::leaveWorldMenu,
                worldMenu::askDelete));
    }

    private void activateWorld() {
        if (worldMenu.isConfirming()) {
            try {
                worldMenu.delete();
            } catch (SaveException e) {
                Gdx.app.error(TITLE, "Löschen nicht möglich", e);
                worldMenu.showMessage(textOf(e));
            }
        } else if (worldMenu.slot().problem() != null) {
            worldMenu.showMessage(textOf(worldMenu.slot().problem()));
        } else {
            play(menu.name(), worldMenu.number(), hosting);
        }
    }

    private void leaveWorldMenu() {
        if (worldMenu.isConfirming()) {
            worldMenu.cancelDelete();
        } else {
            openMainMenu();
        }
    }

    private void showMessage(String text) {
        if (worldMenu == null) {
            menu.showMessage(text);
        } else {
            worldMenu.showMessage(text);
        }
    }

    private String textOf(SaveException e) {
        return textOf(e.problem());
    }

    private String textOf(SaveException.Problem problem) {
        return texts.get("save." + problem.name().toLowerCase(Locale.ROOT));
    }

    /** Startet die Welt auf diesem Platz, bei 0 eine, von der nichts übrig bleibt. */
    private void play(String name, int number, boolean forHosting) {
        try {
            Identity identity = identity();
            GameServer game = openWorld(number);
            start(forHosting ? GameSession.host(data, name, identity, game, options.port())
                    : GameSession.single(data, name, identity, game));
        } catch (SaveException e) {
            Gdx.app.error(TITLE, "Welt nicht spielbar", e);
            showMessage(textOf(e));
        } catch (IdentityException e) {
            reportIdentity(e);
        } catch (IOException e) {
            Gdx.app.error(TITLE, "Hosten nicht möglich", e);
            showMessage(texts.get("menu.port_in_use", Integer.toString(options.port())));
        }
    }

    private GameServer openWorld(int number) throws SaveException {
        long seed = options.seed() != null ? options.seed() : ThreadLocalRandom.current().nextInt(1, Integer.MAX_VALUE);
        if (options.benchmark() != null) {
            return new GameServer(data, Benchmark.world(GameServer.newWorld(seed, data, options.level())),
                    new UnsavedWorld());
        }
        if (number == 0) {
            return new GameServer(seed, data, options.level());
        }
        WorldFolder folder = worlds.open(WorldMenu.idOf(number), GameServer.newWorld(seed, data, options.level()));
        return new GameServer(data, folder.world(), folder);
    }

    /** Messungen hinterlassen keine Dateien im Spielordner. */
    private Identity identity() throws IdentityException {
        if (options.benchmark() != null) {
            return Identity.create();
        }
        if (identityFile == null) {
            try {
                identityFile = IdentityFile.open(options.home());
            } catch (IOException e) {
                throw new IdentityException(e);
            }
        }
        return identityFile.identity();
    }

    private void reportIdentity(IdentityException e) {
        Gdx.app.error(TITLE, "Kennung nicht verfügbar", e);
        showMessage(texts.get("menu.identity", options.home()));
    }

    /** Trennt Fehler der Kennung von denen beim Öffnen des Ports. */
    private static final class IdentityException extends IOException {
        private static final long serialVersionUID = 1;

        IdentityException(IOException cause) {
            super(cause);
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
        join(menu.name(), address);
    }

    private void join(String name, ServerAddress address) {
        try {
            start(GameSession.join(data, name, identity(), address));
        } catch (IdentityException e) {
            reportIdentity(e);
        }
    }

    private void start(GameSession newSession) {
        session = newSession;
        timestep = new FixedTimestep(GameConstants.TICK_NANOS, MAX_TICKS_PER_FRAME);
        lastFrame = System.nanoTime();
        secondsOverTcp = 0;
        helpSeconds = HELP_SECONDS;
        view = new BattleView(data);
        dungeonHud = new DungeonHud(data.worldMap());
        baseHud = new BaseHud(mapArt, texts);
        controls = new PlayerControls(data.weapons().size());
        Gdx.input.setInputProcessor(null);
        Gdx.graphics.setSystemCursor(SystemCursor.Crosshair);
    }

    /** Beendet das laufende Spiel und kehrt ins Menü zurück. */
    private void stop() {
        if (session != null) {
            mapScreen.close();
            basePanel.close();
            session.close();
            session = null;
            Gdx.graphics.setSystemCursor(SystemCursor.Arrow);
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
        if (!isWindowOpen()) {
            controls.readKeys();
        }
        for (int i = 0; i < due; i++) {
            session.client().tick(nextInput(session.client()));
        }
        boolean overTcp = session.client().link().path() == Connection.Path.TCP;
        secondsOverTcp = overTcp ? secondsOverTcp + Gdx.graphics.getDeltaTime() : 0;
    }

    private PlayerInput nextInput(GameClient client) {
        if (client.prediction() == null) {
            return PlayerInput.NONE;
        }
        if (benchmark != null) {
            return benchmark.nextInput();
        }
        controls.startWith(client.prediction().state().weapon());
        return isWindowOpen() ? controls.idle() : controls.next(client.prediction().state());
    }

    /** Verdeckt gerade die Weltkarte oder ein Gebäude das Spiel? Die Figur steht dann still. */
    private boolean isWindowOpen() {
        return mapScreen.isOpen() || basePanel.isOpen();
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
        helpSeconds = Math.max(0, helpSeconds - Gdx.graphics.getDeltaTime());
        if (Gdx.input.isKeyJustPressed(Keys.F1)) {
            helpSeconds = helpSeconds > 0 ? 0 : Float.MAX_VALUE;
        }
        if (Gdx.input.isKeyJustPressed(Keys.F3)) {
            debug = !debug;
        }
        if (Gdx.input.isKeyJustPressed(Keys.F4)) {
            session.nextSimulatedConditions();
            debug = true;
        }
        if (Gdx.input.isKeyJustPressed(Keys.F5)) {
            graphicsPanel.toggleOpen();
        }
        if (graphicsPanel.isOpen()) {
            handlePanelKeys();
        } else if (mapScreen.isOpen()) {
            handleMapKeys(session.client());
        } else if (basePanel.isOpen()) {
            handleBuildingKeys(session.client());
        } else if (Gdx.input.isKeyJustPressed(Keys.ESCAPE)) {
            stop();
            if (worldMenu == null) {
                openMainMenu();
            } else {
                openWorldMenu(hosting, worldMenu.number());
            }
        } else if (session.client().status() == GameClient.Status.PLAYING) {
            handleWorldKeys(session.client());
        }
    }

    /** Alles im Kampf läuft über die Eingaben der Figur, hier geht es um Aufbruch, Gebäude und Tränke. */
    private void handleWorldKeys(GameClient client) {
        handleAnswerKeys(client);
        boolean atPortal = Gdx.input.isKeyJustPressed(Keys.E) && client.isAtPortal();
        BuildingType building = client.building();
        int buildingKey = building == BuildingType.PORTAL ? Keys.B : Keys.E;
        if (Gdx.input.isKeyJustPressed(Keys.F)) {
            client.drinkPotion();
        }
        if (atPortal || Gdx.input.isKeyJustPressed(Keys.M)) {
            openMap(client);
        } else if (building != null && Gdx.input.isKeyJustPressed(buildingKey)) {
            basePanel.open(client, building);
            Gdx.input.setInputProcessor(new PanelInput(basePanel));
            Gdx.graphics.setSystemCursor(SystemCursor.Arrow);
        }
    }

    private void openMap(GameClient client) {
        mapScreen.open(client);
        if (mapScreen.isOpen()) {
            Gdx.input.setInputProcessor(new MapInput(mapScreen));
            Gdx.graphics.setSystemCursor(SystemCursor.Arrow);
        }
    }

    /** Auch nötig, wenn sich die Karte von selbst geschlossen hat. */
    private void leaveMap() {
        mapScreen.close();
        releaseMouse();
    }

    private void leaveBuilding() {
        basePanel.close();
        releaseMouse();
    }

    /** Gibt die Maus nach einem Fenster wieder dem Kampf. */
    private static void releaseMouse() {
        Gdx.input.setInputProcessor(null);
        Gdx.graphics.setSystemCursor(SystemCursor.Crosshair);
    }

    private void handleBuildingKeys(GameClient client) {
        handleAnswerKeys(client);
        if (Gdx.input.isKeyJustPressed(Keys.ESCAPE) || Gdx.input.isKeyJustPressed(Keys.B)) {
            leaveBuilding();
            return;
        }
        if (Gdx.input.isKeyJustPressed(Keys.UP) || Gdx.input.isKeyJustPressed(Keys.W)) {
            basePanel.move(-1);
        }
        if (Gdx.input.isKeyJustPressed(Keys.DOWN) || Gdx.input.isKeyJustPressed(Keys.S)) {
            basePanel.move(1);
        }
        if (Gdx.input.isKeyJustPressed(Keys.E) || Gdx.input.isKeyJustPressed(Keys.ENTER)) {
            basePanel.activate();
        }
    }

    private void handleMapKeys(GameClient client) {
        handleAnswerKeys(client);
        if (Gdx.input.isKeyJustPressed(Keys.ESCAPE) || Gdx.input.isKeyJustPressed(Keys.M)) {
            leaveMap();
            return;
        }
        float step = MAP_PAN_SPEED * Gdx.graphics.getDeltaTime();
        float right = (Gdx.input.isKeyPressed(Keys.D) ? step : 0) - (Gdx.input.isKeyPressed(Keys.A) ? step : 0);
        float up = (Gdx.input.isKeyPressed(Keys.W) ? step : 0) - (Gdx.input.isKeyPressed(Keys.S) ? step : 0);
        if (right != 0 || up != 0) {
            mapScreen.pan(-right, -up);
        }
        if (Gdx.input.isKeyJustPressed(Keys.E) || Gdx.input.isKeyJustPressed(Keys.ENTER)) {
            mapScreen.start();
        }
        if (Gdx.input.isKeyJustPressed(Keys.C)) {
            mapScreen.showSuggestion();
        }
        if (Gdx.input.isKeyJustPressed(Keys.RIGHT)) {
            mapScreen.moveSelection(1, 0);
        }
        if (Gdx.input.isKeyJustPressed(Keys.LEFT)) {
            mapScreen.moveSelection(-1, 0);
        }
        if (Gdx.input.isKeyJustPressed(Keys.UP)) {
            mapScreen.moveSelection(0, 1);
        }
        if (Gdx.input.isKeyJustPressed(Keys.DOWN)) {
            mapScreen.moveSelection(0, -1);
        }
        // Gemeint sind Tastenpositionen: Auf deutschen Tastaturen liegen + und - dort, wo sonst ] und / sind.
        if (Gdx.input.isKeyJustPressed(Keys.NUMPAD_ADD) || Gdx.input.isKeyJustPressed(Keys.RIGHT_BRACKET)) {
            mapScreen.zoom(1);
        }
        if (Gdx.input.isKeyJustPressed(Keys.NUMPAD_SUBTRACT) || Gdx.input.isKeyJustPressed(Keys.SLASH)) {
            mapScreen.zoom(-1);
        }
    }

    private static void handleAnswerKeys(GameClient client) {
        if (Gdx.input.isKeyJustPressed(Keys.R)) {
            client.answer(true);
        }
        if (Gdx.input.isKeyJustPressed(Keys.N)) {
            client.answer(false);
        }
    }

    private void handlePanelKeys() {
        if (Gdx.input.isKeyJustPressed(Keys.ESCAPE)) {
            graphicsPanel.toggleOpen();
        }
        if (Gdx.input.isKeyJustPressed(Keys.UP)) {
            graphicsPanel.move(-1);
        }
        if (Gdx.input.isKeyJustPressed(Keys.DOWN)) {
            graphicsPanel.move(1);
        }
        if (Gdx.input.isKeyJustPressed(Keys.LEFT)) {
            graphicsPanel.change(-1);
        }
        if (Gdx.input.isKeyJustPressed(Keys.RIGHT) || Gdx.input.isKeyJustPressed(Keys.ENTER)) {
            graphicsPanel.change(1);
        }
    }

    private void renderWorld() {
        GameClient client = session.client();
        TileMap map = client.map();
        if (world == null || shownVisit != client.visit()) {
            if (world != null) {
                world.dispose();
                view.clear();
            }
            world = new WorldRenderer(map, client.worldSeed(), data.dungeon(), graphics, moods);
            shownVisit = client.visit();
        }
        for (Message.TileChanged changed : client.drainTileChanges()) {
            world.change(changed.x(), changed.y(), changed.type());
            view.showChange(changed);
        }
        dungeonHud.update(client, Gdx.graphics.getDeltaTime());
        for (BuildingType type : baseHud.update(client, Gdx.graphics.getDeltaTime())) {
            if (client.dungeon() == null) {
                view.showUpgrade((map.spawnTileX() + type.left() + type.width() / 2f) * GameConstants.TILE_SIZE,
                        (map.spawnTileY() + type.bottom() + 1) * GameConstants.TILE_SIZE);
            }
        }
        world.show(client.base());
        boolean buildingWasOpen = basePanel.isOpen();
        basePanel.update();
        if (buildingWasOpen && !basePanel.isOpen()) {
            leaveBuilding();
        }
        if (benchmark != null) {
            benchmark.showMap(mapScreen);
        }
        if (benchmark != null) {
            benchmark.showBuilding(basePanel);
        }
        boolean mapWasOpen = mapScreen.isOpen();
        mapScreen.update(Gdx.graphics.getDeltaTime());
        if (mapWasOpen && !mapScreen.isOpen()) {
            leaveMap();
        }
        // Figur und Kamera runden dieselbe Position, sonst zittert die Figur gegen den Hintergrund.
        Prediction own = client.prediction();
        float alpha = timestep.alpha();
        int x = Math.round(own.renderX(alpha));
        int y = Math.round(own.renderY(alpha));
        GameClient.RemotePlayer watched = client.watched(alpha);
        if (watched != null) {
            x = Math.round(watched.state().x());
            y = Math.round(watched.state().y());
        }
        view.update(client, alpha, Gdx.graphics.getDeltaTime(), x, y);
        camera = CameraView.follow(x, y, map.pixelWidth(), map.pixelHeight());
        controls.aimFrom(camera, x, y);
        if (graphics.isOn(Effect.SCREEN_SHAKE)) {
            camera = camera.shifted(view.shakeX(), view.shakeY(), map.pixelWidth(), map.pixelHeight());
        }
        double hour = graphicsPanel.shownHour(serverHour(client));
        String place = graphicsPanel.place();
        if (place == null && client.dungeon() != null) {
            place = data.worldMap().biome(client.dungeon().level());
        }
        if (benchmark != null) {
            Benchmark.Step step = benchmark.step();
            hour = step.hour();
            place = step.room() != null ? place : step.place();
            if (graphics.quality() != step.quality()) {
                graphics.setQuality(step.quality());
            }
        }
        world.render(new WorldRenderer.Scene(camera, view.figures(), view.marks(), view.glows(), view.bursts(),
                hour, place, client.trapTick(), Gdx.graphics.getDeltaTime()));
    }

    private double serverHour(GameClient client) {
        return data.world().hourAt(client.lastServerTick());
    }

    /** Namen, Balken und Zahlen stehen über dem fertigen Bild, damit sie bei jedem Licht gut lesbar sind. */
    private void drawWorldLabels() {
        batch.setProjectionMatrix(projection.setToOrtho2D(camera.left(), camera.bottom(),
                PixelViewport.WIDTH, PixelViewport.HEIGHT));
        batch.begin();
        hud.drawWorld(overlay, batch, view);
        baseHud.drawWorld(overlay, batch);
        batch.end();
    }

    private void drawOverlay() {
        batch.setProjectionMatrix(projection.setToOrtho2D(0, 0, PixelViewport.WIDTH, PixelViewport.HEIGHT));
        batch.begin();
        if (session == null) {
            if (worldMenu == null) {
                menu.draw(overlay, batch, texts);
            } else {
                worldMenu.draw(overlay, batch, texts, hosting);
            }
        } else {
            drawSessionOverlay(session.client());
        }
        batch.end();
    }

    private void drawSessionOverlay(GameClient client) {
        switch (client.status()) {
            case CONNECTING -> overlay.drawCenter(batch, texts.get("status.connecting"), texts.get("hint.back"));
            case PLAYING -> {
                if (graphicsPanel.isOpen()) {
                    graphicsPanel.draw(overlay, batch, texts, serverHour(client));
                    return;
                }
                if (mapScreen.isOpen()) {
                    mapScreen.draw(overlay, batch, texts);
                    dungeonHud.drawOverMap(overlay, batch, texts, client);
                    return;
                }
                if (client.map() != null) {
                    hud.draw(overlay, batch, texts, client, view);
                    baseHud.draw(overlay, batch, client, basePanel.isOpen());
                    if (basePanel.isOpen()) {
                        basePanel.draw(overlay, batch);
                        dungeonHud.drawOverMap(overlay, batch, texts, client);
                        return;
                    }
                    dungeonHud.draw(overlay, batch, texts, client);
                }
                if (secondsOverTcp > UDP_HINT_SECONDS) {
                    overlay.drawHelp(batch, texts.get("hint.tcp_only"), texts.get("hint.tcp_only2"));
                } else if (helpSeconds > 0 && benchmark == null) {
                    overlay.drawHelp(batch, texts.get("hint.move"), texts.get("hint.fight"), texts.get("hint.keys"));
                }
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
        lines.add(texts.get("debug.graphics", world.spriteCount(), world.drawCalls(),
                GraphicsPanel.clock(serverHour(client))));
        lines.add(texts.get("debug.position", x, y, x / GameConstants.TILE_SIZE, y / GameConstants.TILE_SIZE));
        lines.add(texts.get("debug.server", Integer.toString(client.lastServerTick()), own.corrections()));
        lines.add(texts.get("debug.link", texts.get("link." + link.path().name().toLowerCase(Locale.ROOT)),
                link.pingMillis(), client.playerCount()));
        lines.add(texts.get("debug.simulation", simulated.pingMillis(), simulated.jitterMillis(),
                simulated.lossPercent()));
        lines.add(texts.get("debug.fight", client.enemies(0).size(), client.shots(0).size()));
        lines.add(texts.get("debug.seed", Long.toString(client.worldSeed())));
    }
}
