package terra.client.core;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;

import terra.client.render.PixelViewport;
import terra.client.render.Quality;
import terra.shared.entity.InputButtons;

/**
 * Spielt feste Szenen ohne Bildsynchronisation ab, misst die Zeit je Bild und speichert von jeder Szene
 * ein Bildschirmfoto. Die Figur läuft dabei hin und her.
 */
final class Benchmark {
    /** {@code place} ist {@code null} für die Tageszeit. */
    record Step(String name, Quality quality, double hour, String place) {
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
            new Step("hoch-vulkan", Quality.HIGH, 12, "volcano"));

    private final Path folder;
    private final List<String> report = new ArrayList<>();
    private final List<Float> frames = new ArrayList<>();
    private int index;
    private float stepTime;
    private float totalTime;

    Benchmark(Path folder) {
        this.folder = folder;
        report.add(String.format(Locale.ROOT, "%-18s %8s %12s %12s %8s", "Szene", "FPS", "Mittel ms", "99% ms", "Sprites"));
    }

    Step step() {
        return STEPS.get(index);
    }

    /** Tasten der laufenden Figur. */
    int buttons() {
        return (int) (totalTime / TURN_SECONDS) % 2 == 0 ? InputButtons.RIGHT : InputButtons.LEFT;
    }

    /**
     * Nach jedem gezeichneten Bild aufrufen, solange der Puffer mit dem fertigen Bild noch aktiv ist.
     *
     * @return ob alle Szenen fertig sind
     */
    boolean frameDone(float delta, int sprites) {
        stepTime += delta;
        totalTime += delta;
        if (stepTime > WARM_UP_SECONDS) {
            frames.add(delta * 1000);
        }
        if (stepTime < WARM_UP_SECONDS + MEASURE_SECONDS) {
            return false;
        }
        try {
            finishStep(sprites);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        frames.clear();
        stepTime = 0;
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
        report.add(String.format(Locale.ROOT, "%-18s %8.0f %12.2f %12.2f %8d", step().name(), 1000 / mean, mean,
                sorted[(int) (sorted.length * 0.99)], sprites));
        Files.createDirectories(folder);
        Files.write(folder.resolve("messung.txt"), report);
        Pixmap image = Pixmap.createFromFrameBuffer(0, 0, PixelViewport.WIDTH, PixelViewport.HEIGHT);
        PixmapIO.writePNG(Gdx.files.absolute(folder.resolve(step().name() + ".png").toAbsolutePath().toString()),
                image, -1, true);
        image.dispose();
    }
}
