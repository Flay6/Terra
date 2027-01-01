package terra.client.core;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;

import terra.client.net.GameClient;
import terra.client.render.PixelViewport;
import terra.client.render.Quality;
import terra.client.ui.BasePanel;
import terra.client.ui.WorldMapScreen;
import terra.server.save.WorldSave;
import terra.shared.base.BaseState;
import terra.shared.base.BuildingType;
import terra.shared.base.Resources;
import terra.shared.data.GameData;
import terra.shared.dungeon.Room;
import terra.shared.dungeon.RoomType;
import terra.shared.entity.EnemyAction;
import terra.shared.entity.InputButtons;
import terra.shared.entity.PlayerInput;
import terra.shared.entity.PlayerState;

/**
 * Spielt feste Szenen ohne Bildsynchronisation ab, misst die Zeit je Bild und speichert von jeder Szene
 * ein Bildschirmfoto. Die Figur läuft dabei hin und her.
 */
final class Benchmark {
    /**
     * @param place {@code null} für die Tageszeit
     * @param fight Gegner suchen und kämpfen statt hin und her zu laufen
     * @param room  im Dungeon warten, bis die Figur in einem solchen Raum ist, {@code null} außerhalb
     * @param map   Ausschnitt der Weltkarte oder {@code null}
     * @param panel Gebäude, dessen Fenster offen ist, oder {@code null}
     */
    record Step(String name, Quality quality, double hour, String place, boolean fight, RoomType room, MapPart map,
                BuildingType panel) {
        private Step(String name, Quality quality, double hour, String place) {
            this(name, quality, hour, place, false, null, null, null);
        }

        private Step(String name, Quality quality, double hour, String place, boolean fight) {
            this(name, quality, hour, place, fight, null, null, null);
        }

        private Step(String name, RoomType room) {
            this(name, Quality.HIGH, 12, null, false, room, null, null);
        }

        private Step(String name, int level, int zoomSteps) {
            this(name, Quality.HIGH, 12, null, false, null, new MapPart(level, zoomSteps), null);
        }

        private Step(String name, BuildingType panel) {
            this(name, Quality.HIGH, 16, null, false, null, null, panel);
        }

        /** Spielt die Figur hier selbstständig, statt nur hin und her zu laufen? */
        boolean isPlayed() {
            return fight || room != null;
        }

        boolean hasOverlay() {
            return isPlayed() || map != null || panel != null;
        }
    }

    record MapPart(int level, int zoomSteps) {
    }

    private static final float WARM_UP_SECONDS = 0.5f;
    private static final float MEASURE_SECONDS = 1.2f;
    private static final float TURN_SECONDS = 0.85f;
    private static final List<Step> STEPS = List.of(
            new Step("hoch-morgen", Quality.HIGH, 8.5, null),
            new Step("hoch-mittag", Quality.HIGH, 13, null),
            new Step("hoch-abend", Quality.HIGH, 18.8, null),
            new Step("hoch-nacht", Quality.HIGH, 23, null),
            new Step("mittel-morgen", Quality.MEDIUM, 8.5, null),
            new Step("niedrig-morgen", Quality.LOW, 8.5, null),
            new Step("hoch-walddungeon", Quality.HIGH, 12, "forest"),
            new Step("hoch-vulkan", Quality.HIGH, 12, "volcano"),
            new Step("basis-schmiede", BuildingType.FORGE),
            new Step("basis-haendler", BuildingType.TRADER),
            new Step("karte-anfang", 1, 0),
            new Step("karte-nah", 17, 1),
            new Step("karte-weit", 30, -2),
            new Step("karte-wueste-eis", 60, -1),
            new Step("karte-vulkan-schatten", 100, 0),
            new Step("karte-fern", 99_997, 0),
            new Step("kampf-morgen", Quality.HIGH, 8.5, null, true),
            new Step("kampf-mittag", Quality.HIGH, 13, null, true),
            new Step("kampf-nacht", Quality.HIGH, 23, null, true),
            new Step("kampf-niedrig", Quality.LOW, 17, null, true),
            new Step("kampf-hoehle", Quality.HIGH, 12, "cave", true),
            // Reihenfolge der Räume im Dungeon von Level 1 zum festen Seed der Gradle-Aufgabe.
            new Step("dungeon-start", RoomType.START),
            new Step("dungeon-kampf", RoomType.COMBAT),
            new Step("dungeon-falle", RoomType.TRAP),
            new Step("dungeon-raetsel", RoomType.PUZZLE),
            new Step("dungeon-schatz", RoomType.TREASURE),
            new Step("dungeon-ziel", RoomType.GOAL),
            new Step("karte-geschafft", 2, 1));
    /** Länger wird vor einer Kampfszene nicht nach Gegnern gesucht. */
    private static final float MAX_SEARCH_SECONDS = 20;
    private static final float MAX_ROOM_SEARCH_SECONDS = 90;
    /** So lange ist die Figur schon im Raum, bevor das Bild entsteht. */
    private static final float ROOM_SECONDS = 0.3f;

    private final Path folder;
    private final GameClient client;
    private final DemoPlayer fighter;
    private final DemoPlayer explorer;
    private final List<String> report = new ArrayList<>();
    private final List<Float> frames = new ArrayList<>();
    private int index;
    private float stepTime;
    private float totalTime;
    private float searchTime;
    private boolean searchDone;
    private MapPart shownMap;

    Benchmark(Path folder, GameClient client, GameData data) {
        this.folder = folder;
        this.client = client;
        this.fighter = new DemoPlayer(client, data, 3);
        this.explorer = new DemoPlayer(client, data, 3, 1);
        report.add(String.format(Locale.ROOT, "%-22s %8s %12s %12s %8s", "Szene", "FPS", "Mittel ms", "99% ms", "Sprites"));
    }

    Step step() {
        return STEPS.get(index);
    }

    /** Eingabe der Figur für den nächsten Tick. */
    PlayerInput nextInput() {
        if (step().room() != null || client.dungeon() != null) {
            return explorer.next();
        }
        if (step().fight()) {
            return fighter.next();
        }
        return PlayerInput.keys((int) (totalTime / TURN_SECONDS) % 2 == 0 ? InputButtons.RIGHT : InputButtons.LEFT);
    }

    /** Öffnet oder schließt die Weltkarte passend zur Szene. */
    void showMap(WorldMapScreen screen) {
        MapPart wanted = client.dungeon() == null ? step().map() : null;
        if (Objects.equals(wanted, shownMap)) {
            return;
        }
        shownMap = wanted;
        screen.close();
        if (wanted != null) {
            screen.open(client);
            screen.show(wanted.level(), wanted.zoomSteps());
        }
    }

    /** Öffnet das Fenster des Gebäudes dieser Szene, auch wenn die Figur nicht davor steht. */
    void showBuilding(BasePanel panel) {
        BuildingType wanted = client.dungeon() == null ? step().panel() : null;
        if (wanted == null) {
            panel.close();
        } else if (!panel.isOpen()) {
            panel.open(client, wanted);
        }
    }

    /** Welt der Messung: Jedes Gebäude hat eine andere Ausbaustufe, damit alle Bilder vorkommen. */
    static WorldSave world(WorldSave fresh) {
        return new WorldSave(fresh.seed(), fresh.freeLevel(), fresh.completed(),
                new BaseState(List.of(3, 4, 7, 10, 5, 1), new Resources(180, 95, 42, 3)), fresh.clock());
    }

    private boolean isInWantedRoom() {
        PlayerState self = client.prediction().state();
        Room room = client.dungeon() == null ? null : client.dungeon().roomAt(self.x(), self.y());
        return room != null && room.type() == step().room();
    }

    /** Mindestens ein Gegner greift in der Nähe an. */
    private boolean isFighting() {
        PlayerState self = client.prediction().state();
        return client.enemies(0).stream().anyMatch(enemy -> enemy.state().action() == EnemyAction.WINDUP
                && Math.abs(enemy.state().x() - self.x()) < 200 && Math.abs(enemy.state().y() - self.y()) < 120);
    }

    /**
     * Nach jedem gezeichneten Bild aufrufen, solange der Puffer mit dem fertigen Bild noch aktiv ist.
     *
     * @return ob alle Szenen fertig sind
     */
    boolean frameDone(float delta, int sprites) {
        stepTime += delta;
        totalTime += delta;
        if (step().room() != null) {
            return roomFrameDone(delta, sprites);
        }
        if (step().fight() && !searchDone) {
            searchTime += delta;
            searchDone = isFighting() || searchTime > MAX_SEARCH_SECONDS;
            stepTime = 0;
            return false;
        }
        if (client.dungeon() != null && searchTime < MAX_ROOM_SEARCH_SECONDS) {
            searchTime += delta;
            stepTime = 0;
            return false;
        }
        if (stepTime > WARM_UP_SECONDS) {
            frames.add(delta * 1000);
        }
        float end = WARM_UP_SECONDS + MEASURE_SECONDS;
        // Das Bild einer Kampfszene soll möglichst auch einen angekündigten Angriff zeigen.
        if (stepTime < end || step().fight() && !isFighting() && stepTime < 4 * end) {
            return false;
        }
        return finish(sprites);
    }

    /** Im Dungeon zählt jedes Bild im gesuchten Raum, ein fester Ablauf wie draußen ginge am Spiel vorbei. */
    private boolean roomFrameDone(float delta, int sprites) {
        searchTime += delta;
        boolean givenUp = searchTime > MAX_ROOM_SEARCH_SECONDS;
        if (isInWantedRoom() || givenUp) {
            frames.add(delta * 1000);
        } else {
            stepTime = 0;
        }
        if (stepTime < ROOM_SECONDS && !givenUp) {
            return false;
        }
        return finish(sprites);
    }

    private boolean finish(int sprites) {
        try {
            finishStep(sprites);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        frames.clear();
        stepTime = 0;
        searchTime = 0;
        searchDone = false;
        index++;
        if (index < STEPS.size()) {
            return false;
        }
        index = STEPS.size() - 1;
        return true;
    }

    private void finishStep(int sprites) throws IOException {
        float[] sorted = new float[frames.size()];
        for (int i = 0; i < sorted.length; i++) {
            sorted[i] = frames.get(i);
        }
        Arrays.sort(sorted);
        double sum = 0;
        for (float value : sorted) {
            sum += value;
        }
        double mean = sum / sorted.length;
        report.add(String.format(Locale.ROOT, "%-22s %8.0f %12.2f %12.2f %8d", step().name(), 1000 / mean, mean,
                sorted[(int) (sorted.length * 0.99)], sprites));
        Files.createDirectories(folder);
        Files.write(folder.resolve("messung.txt"), report);
        Pixmap image = Pixmap.createFromFrameBuffer(0, 0, PixelViewport.WIDTH, PixelViewport.HEIGHT);
        PixmapIO.writePNG(Gdx.files.absolute(folder.resolve(step().name() + ".png").toAbsolutePath().toString()),
                image, -1, true);
        image.dispose();
    }
}
