package terra.client.core;

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.graphics.glutils.HdpiMode;

import terra.client.render.PixelViewport;

/** Startpunkt des Desktop-Clients. */
public final class DesktopLauncher {
    private DesktopLauncher() {
    }

    public static void main(String[] args) {
        LaunchOptions options;
        try {
            options = LaunchOptions.parse(args);
        } catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
            System.exit(2);
            return;
        }
        Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
        config.setTitle(TerraGame.TITLE);
        config.setWindowedMode(TerraGame.WINDOW_WIDTH, TerraGame.WINDOW_HEIGHT);
        if (options.window() != null) {
            config.setWindowedMode(options.window().width(), options.window().height());
            config.setWindowPosition(options.window().x(), options.window().y());
        }
        config.setWindowSizeLimits(PixelViewport.WIDTH, PixelViewport.HEIGHT, -1, -1);
        config.setHdpiMode(HdpiMode.Pixels);
        config.useVsync(options.benchmark() == null);
        config.setForegroundFPS(0);
        new Lwjgl3Application(new TerraGame(options), config);
    }
}
