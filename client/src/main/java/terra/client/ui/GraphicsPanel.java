package terra.client.ui;

import java.util.List;
import java.util.Locale;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;

import terra.client.render.Effect;
import terra.client.render.GraphicsSettings;
import terra.client.render.Quality;

/**
 * Grafikmenü über dem laufenden Spiel: Stufe, Uhrzeit, Ort und jeder Effekt einzeln. Uhrzeit und Ort
 * ändern nur die eigene Ansicht, die echte Uhrzeit bestimmt der Server.
 */
public final class GraphicsPanel {
    private static final int HOUR_STEP = 1;
    private static final int HOURS = 24;
    private static final int LEFT = 8;
    private static final int TOP = 300;
    private static final int WIDTH = 236;
    private static final int SPACING = 19;
    private static final int PADDING = 8;
    private static final int FIXED_LINES = 3;

    private final GraphicsSettings settings;
    private final List<String> places;
    private int selected;
    private int hourOffset;
    /** 0 = Tageszeit, danach die Orte der Reihe nach. */
    private int place;
    private boolean open;

    public GraphicsPanel(GraphicsSettings settings, List<String> places) {
        this.settings = settings;
        this.places = places;
    }

    public boolean isOpen() {
        return open;
    }

    public void toggleOpen() {
        open = !open;
    }

    public void move(int step) {
        selected = Math.floorMod(selected + step, FIXED_LINES + Effect.values().length);
    }

    /** Ändert die gewählte Zeile, {@code step} ist -1 oder 1. */
    public void change(int step) {
        switch (selected) {
            case 0 -> settings.setQuality(Quality.values()[
                    Math.floorMod(settings.quality().ordinal() + step, Quality.values().length)]);
            case 1 -> hourOffset = Math.floorMod(hourOffset + step * HOUR_STEP, HOURS);
            case 2 -> place = Math.floorMod(place + step, places.size() + 1);
            default -> settings.toggle(Effect.values()[selected - FIXED_LINES]);
        }
    }

    /** Uhrzeit der Ansicht zur Uhrzeit des Servers. */
    public double shownHour(double serverHour) {
        return (serverHour + hourOffset) % HOURS;
    }

    /** Gewählter Ort oder {@code null} für die Tageszeit. */
    public String place() {
        return place == 0 ? null : places.get(place - 1);
    }

    public void draw(Overlay overlay, Batch batch, Texts texts, double serverHour) {
        int height = (FIXED_LINES + Effect.values().length + 1) * SPACING + 2 * PADDING;
        overlay.drawPanel(batch, LEFT, TOP + PADDING - height, WIDTH, height);
        overlay.drawText(batch, texts.get("graphics.title"), LEFT + PADDING, TOP, Color.GOLD);
        drawLine(overlay, batch, 0, texts.get("graphics.quality",
                texts.get("quality." + key(settings.quality()))));
        drawLine(overlay, batch, 1, texts.get(hourOffset == 0 ? "graphics.hour" : "graphics.hour_shifted",
                clock(shownHour(serverHour))));
        drawLine(overlay, batch, 2, texts.get("graphics.place",
                texts.get("place." + (place == 0 ? "day" : place()))));
        for (Effect effect : Effect.values()) {
            drawLine(overlay, batch, FIXED_LINES + effect.ordinal(), texts.get("graphics.effect",
                    texts.get("effect." + key(effect)),
                    texts.get(settings.isOn(effect) ? "graphics.on" : "graphics.off")));
        }
        overlay.drawBottom(batch, texts.get("hint.graphics"));
    }

    public static String clock(double hour) {
        int minutes = (int) (hour * 60);
        return String.format(Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60);
    }

    private void drawLine(Overlay overlay, Batch batch, int index, String text) {
        overlay.drawText(batch, index == selected ? "> " + text : text, LEFT + PADDING, TOP - (index + 1) * SPACING,
                index == selected ? Color.GOLD : Color.WHITE);
    }

    private static String key(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }
}
