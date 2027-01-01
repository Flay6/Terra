package terra.client.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import terra.shared.base.BuildingType;
import terra.shared.base.Resource;
import terra.shared.base.Resources;
import terra.shared.combat.Balancing;
import terra.shared.core.ShortNumber;
import terra.shared.data.BaseConfig;

/** Texte zu Gebäuden und Rohstoffen. */
final class BaseTexts {
    private BaseTexts() {
    }

    static String name(Texts texts, BuildingType type) {
        return texts.get("building." + type.id());
    }

    /** Zum Beispiel „12 Holz, 4 Erz“, ohne leere Mengen. */
    static String list(Texts texts, Resources resources) {
        List<String> parts = new ArrayList<>();
        for (Resource resource : Resource.values()) {
            if (resources.get(resource) > 0) {
                parts.add(texts.get("resource.amount", ShortNumber.format(resources.get(resource)),
                        texts.get("resource." + resource.id())));
            }
        }
        return parts.isEmpty() ? texts.get("resource.none") : String.join(", ", parts);
    }

    /** Wirkung eines Gebäudes auf dieser Stufe. */
    static String effect(Texts texts, BaseConfig config, Balancing balancing, BuildingType type, int level) {
        if (level == 0) {
            return texts.get("effect_of.nothing");
        }
        String key = "effect_of." + type.id();
        return switch (type) {
            case PORTAL -> texts.get(key, percent(config.lootPerLevel() * (level - 1)));
            case FORGE -> texts.get(key, percent(config.attackPerLevel() * level));
            case ALCHEMIST -> texts.get(key, balancing.maxPotions(level), percent(balancing.potionHeal(level)));
            case STORAGE -> texts.get(key, ShortNumber.format(balancing.capacity(level)));
            case TRAINING -> texts.get(key, percent(config.healthPerLevel() * level),
                    ShortNumber.format(config.defensePerLevel() * level));
            case TRADER -> texts.get(key, percent(config.discountPerLevel() * level),
                    percent(config.sellPerLevel() * level));
        };
    }

    private static String percent(double share) {
        double value = share * 100;
        return Math.abs(value - Math.rint(value)) < 0.05 ? Long.toString(Math.round(value))
                : String.format(Locale.GERMAN, "%.1f", value);
    }
}
