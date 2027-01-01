package terra.client.render;

import java.util.EnumSet;
import java.util.Set;

/** Grafikstufen mit ihren Effekten und dem Anteil der gezeichneten Kleinpflanzen. */
public enum Quality {
    LOW(0.45f, EnumSet.of(Effect.WIND, Effect.SHADOWS, Effect.POINT_LIGHTS, Effect.SCREEN_SHAKE)),
    MEDIUM(0.75f, EnumSet.complementOf(EnumSet.of(Effect.BLOOM))),
    HIGH(1, EnumSet.allOf(Effect.class));

    private final float plantDensity;
    private final Set<Effect> effects;

    Quality(float plantDensity, Set<Effect> effects) {
        this.plantDensity = plantDensity;
        this.effects = Set.copyOf(effects);
    }

    public float plantDensity() {
        return plantDensity;
    }

    public Set<Effect> effects() {
        return effects;
    }
}
