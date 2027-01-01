package terra.client.render;

import java.util.EnumSet;
import java.util.Set;

/** Gewählte Grafikstufe. Jeder Effekt lässt sich danach noch einzeln umschalten. */
public final class GraphicsSettings {
    private Quality quality;
    private Set<Effect> effects;

    public GraphicsSettings(Quality quality) {
        setQuality(quality);
    }

    public Quality quality() {
        return quality;
    }

    /** Wählt eine Stufe und setzt alle Effekte auf deren Vorgabe. */
    public void setQuality(Quality newQuality) {
        quality = newQuality;
        effects = EnumSet.copyOf(newQuality.effects());
    }

    public boolean isOn(Effect effect) {
        return effects.contains(effect);
    }

    public void toggle(Effect effect) {
        if (!effects.remove(effect)) {
            effects.add(effect);
        }
    }

    public float plantDensity() {
        return quality.plantDensity();
    }
}
