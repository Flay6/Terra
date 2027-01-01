package terra.client.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import terra.client.render.Effect;
import terra.client.render.GraphicsSettings;
import terra.client.render.Quality;

class GraphicsPanelTest {
    private final GraphicsSettings settings = new GraphicsSettings(Quality.HIGH);
    private final GraphicsPanel panel = new GraphicsPanel(settings, List.of("cave", "ice"));

    @Test
    void changesQualityHourPlaceAndEffects() {
        panel.change(1);
        assertEquals(Quality.LOW, settings.quality());
        panel.move(1);
        panel.change(-1);
        assertEquals(23.5, panel.shownHour(0.5), 1e-6);
        panel.change(1);
        assertEquals(0.5, panel.shownHour(0.5), 1e-6);
        panel.move(1);
        assertNull(panel.place());
        panel.change(1);
        assertEquals("cave", panel.place());
        panel.change(-1);
        assertNull(panel.place());
        panel.change(-1);
        assertEquals("ice", panel.place());
        panel.move(1);
        assertTrue(settings.isOn(Effect.values()[0]));
        panel.change(1);
        assertFalse(settings.isOn(Effect.values()[0]));
    }

    @Test
    void formatsClock() {
        assertEquals("08:30", GraphicsPanel.clock(8.5));
        assertEquals("23:59", GraphicsPanel.clock(23.999));
    }
}
