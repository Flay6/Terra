package terra.client.ui;

import java.util.Locale;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.utils.I18NBundle;

/** Texte aus assets/i18n. */
public final class Texts {
    private final I18NBundle bundle = I18NBundle.createBundle(Gdx.files.internal("i18n/texts"), Locale.GERMAN);

    public String get(String key, Object... arguments) {
        return bundle.format(key, arguments);
    }
}
