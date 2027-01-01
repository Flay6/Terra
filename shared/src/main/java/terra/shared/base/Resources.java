package terra.shared.base;

import java.util.function.LongBinaryOperator;
import java.util.function.LongUnaryOperator;

/** Mengen aller Rohstoffe, nie negativ und nie über {@link #MAX}. */
public record Resources(long wood, long stone, long ore, long core) {
    /** Weit über allem, was im Spiel vorkommt, und weit unter dem Überlauf von {@code long}. */
    public static final long MAX = 1_000_000_000_000_000L;
    public static final Resources NONE = new Resources(0, 0, 0, 0);

    public Resources {
        wood = Math.clamp(wood, 0, MAX);
        stone = Math.clamp(stone, 0, MAX);
        ore = Math.clamp(ore, 0, MAX);
        core = Math.clamp(core, 0, MAX);
    }

    public static Resources of(Resource resource, long amount) {
        return NONE.with(resource, amount);
    }

    public long get(Resource resource) {
        return switch (resource) {
            case WOOD -> wood;
            case STONE -> stone;
            case ORE -> ore;
            case CORE -> core;
        };
    }

    public Resources with(Resource resource, long amount) {
        return switch (resource) {
            case WOOD -> new Resources(amount, stone, ore, core);
            case STONE -> new Resources(wood, amount, ore, core);
            case ORE -> new Resources(wood, stone, amount, core);
            case CORE -> new Resources(wood, stone, ore, amount);
        };
    }

    public Resources plus(Resources other) {
        return combine(other, Long::sum);
    }

    /** Was fehlt, zählt als 0. Vorher mit {@link #covers} prüfen, ob genug da ist. */
    public Resources minus(Resources other) {
        return combine(other, (a, b) -> a - b);
    }

    /** Reicht es für alle Mengen von {@code cost}? */
    public boolean covers(Resources cost) {
        return wood >= cost.wood && stone >= cost.stone && ore >= cost.ore && core >= cost.core;
    }

    public Resources atMost(long limit) {
        return each(amount -> Math.min(amount, limit));
    }

    public Resources each(LongUnaryOperator change) {
        return new Resources(change.applyAsLong(wood), change.applyAsLong(stone), change.applyAsLong(ore),
                change.applyAsLong(core));
    }

    public boolean isEmpty() {
        return equals(NONE);
    }

    private Resources combine(Resources other, LongBinaryOperator rule) {
        return new Resources(rule.applyAsLong(wood, other.wood), rule.applyAsLong(stone, other.stone),
                rule.applyAsLong(ore, other.ore), rule.applyAsLong(core, other.core));
    }
}
