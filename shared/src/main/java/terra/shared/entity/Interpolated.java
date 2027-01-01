package terra.shared.entity;

/** Zustand, den der Client zwischen zwei Updates flüssig überblendet. */
public interface Interpolated<T extends Interpolated<T>> {
    float x();

    float y();

    /** Zustand auf dem Weg zu {@code next}, {@code share} läuft von 0 bis 1. */
    T towards(T next, float share);

    static float mix(float from, float to, float share) {
        return from + (to - from) * share;
    }
}
