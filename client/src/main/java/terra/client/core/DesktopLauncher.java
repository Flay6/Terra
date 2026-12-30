package terra.client.core;

import java.util.concurrent.ThreadLocalRandom;

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.graphics.glutils.HdpiMode;

import terra.client.render.PixelViewport;

/** Startpunkt des Desktop-Clients. Mit {@code --seed=<Zahl>} lässt sich eine Karte wiederholen. */
public final class DesktopLauncher {
    private static final String SEED_OPTION = "--seed=";

    private DesktopLauncher() {
    }

    public static void main(String[] args) {
        long seed;
        try {
            seed = readSeed(args);
        } catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
            System.exit(2);
            return;
        }
        Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
        config.setTitle("Terra");
        config.setWindowedMode(TerraGame.WINDOW_WIDTH, TerraGame.WINDOW_HEIGHT);
        config.setWindowSizeLimits(PixelViewport.WIDTH, PixelViewport.HEIGHT, -1, -1);
        config.setHdpiMode(HdpiMode.Pixels);
        config.useVsync(true);
        new Lwjgl3Application(new TerraGame(seed), config);
    }

    static long readSeed(String[] args) {
        long seed = ThreadLocalRandom.current().nextInt(1, Integer.MAX_VALUE);
        for (String argument : args) {
            if (!argument.startsWith(SEED_OPTION)) {
                throw new IllegalArgumentException("Unbekannte Option: " + argument + " (erlaubt: --seed=<Zahl>)");
            }
            String value = argument.substring(SEED_OPTION.length());
            try {
                seed = Long.parseLong(value);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Seed muss eine ganze Zahl sein: " + value, e);
            }
        }
        return seed;
    }
}
