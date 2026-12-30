package terra.client.render;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Disposable;

/** Lädt Sprites aus assets/. Fehlt eine Datei oder passt ihre Größe nicht, erscheint der Platzhalter. */
final class SpriteLoader implements Disposable {
    private static final String TAG = "Sprites";

    private final List<Texture> textures = new ArrayList<>();

    /** Lädt einen Bogen und teilt ihn in Zeilen und Spalten gleich großer Einzelbilder. */
    TextureRegion[][] sheet(String path, int frameWidth, int frameHeight, Supplier<Pixmap> placeholder) {
        Pixmap pixmap = placeholder.get();
        FileHandle file = Gdx.files.internal(path);
        if (file.exists()) {
            Pixmap loaded = new Pixmap(file);
            if (loaded.getWidth() == pixmap.getWidth() && loaded.getHeight() == pixmap.getHeight()) {
                pixmap.dispose();
                pixmap = loaded;
            } else {
                Gdx.app.error(TAG, path + ": erwartet " + pixmap.getWidth() + "x" + pixmap.getHeight()
                        + ", gefunden " + loaded.getWidth() + "x" + loaded.getHeight());
                loaded.dispose();
            }
        }
        Texture texture = new Texture(pixmap);
        texture.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        pixmap.dispose();
        textures.add(texture);
        return TextureRegion.split(texture, frameWidth, frameHeight);
    }

    @Override
    public void dispose() {
        textures.forEach(Texture::dispose);
    }
}
