package terra.client.render;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.PixmapPacker;
import com.badlogic.gdx.graphics.g2d.PixmapPacker.PixmapPackerRectangle;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Disposable;

/**
 * Viele Sprites auf einer einzigen Textur, damit die ganze Welt in wenigen Zeichenaufrufen entsteht.
 * Die Dateien bleiben einzeln austauschbar, gepackt wird erst beim Laden.
 */
final class SpriteAtlas implements Disposable {
    private static final String TAG = "Sprites";
    private static final int SIZE = 1024;
    /** Blätter und Gräser lesen beim Bewegen bis zu zwei Pixel neben ihrem Bild. */
    private static final int PADDING = 4;
    private static final int BLOB_WIDTH = 32;
    private static final int BLOB_HEIGHT = 16;

    private final Texture texture;
    private final Map<SpriteSheet, TextureRegion[][]> regions = new EnumMap<>(SpriteSheet.class);
    private final TextureRegion blob;

    /** Alles, was in der Landschaft steht oder sich darin bewegt. */
    static SpriteAtlas ofWorld() {
        return new SpriteAtlas(Stream.of(SpriteSheet.values()).filter(sheet -> !sheet.isGround() && !sheet.isMap())
                .toList());
    }

    static SpriteAtlas ofMap() {
        return new SpriteAtlas(Stream.of(SpriteSheet.values()).filter(SpriteSheet::isMap).toList());
    }

    private SpriteAtlas(List<SpriteSheet> sheets) {
        PixmapPacker packer = new PixmapPacker(SIZE, SIZE, Pixmap.Format.RGBA8888, PADDING, false);
        for (SpriteSheet sheet : sheets) {
            pack(packer, sheet);
        }
        Pixmap ellipse = ellipse();
        packer.pack("blob", ellipse);
        ellipse.dispose();
        if (packer.getPages().size != 1) {
            throw new IllegalStateException("Die Sprites passen nicht mehr auf eine Textur mit " + SIZE + " Pixeln");
        }
        texture = new Texture(packer.getPages().first().getPixmap());
        texture.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        for (SpriteSheet sheet : sheets) {
            regions.put(sheet, regions(packer, sheet));
        }
        blob = region(packer.getRect("blob"));
        packer.dispose();
    }

    Texture texture() {
        return texture;
    }

    TextureRegion get(SpriteSheet sheet, int column, int row) {
        return regions.get(sheet)[row][column];
    }

    /** Weiße Ellipse für den Kontaktschatten unter Figuren und Stämmen. */
    TextureRegion blob() {
        return blob;
    }

    /** Lädt eine Bilddatei. Fehlt sie oder passt ihre Größe nicht, kommt der Platzhalter. */
    static Pixmap load(SpriteSheet sheet) {
        FileHandle file = Gdx.files.internal("sprites/" + sheet.fileName());
        if (!file.exists()) {
            Gdx.app.error(TAG, file.path() + " fehlt, es erscheint ein Platzhalter");
            return PlaceholderArt.draw(sheet);
        }
        Pixmap loaded = new Pixmap(file);
        if (loaded.getWidth() == sheet.width() && loaded.getHeight() == sheet.height()) {
            return loaded;
        }
        Gdx.app.error(TAG, file.path() + ": erwartet " + sheet.width() + "x" + sheet.height()
                + ", gefunden " + loaded.getWidth() + "x" + loaded.getHeight());
        loaded.dispose();
        return PlaceholderArt.draw(sheet);
    }

    private static void pack(PixmapPacker packer, SpriteSheet sheet) {
        Pixmap image = load(sheet);
        for (int row = 0; row < sheet.rows(); row++) {
            for (int column = 0; column < sheet.columns(); column++) {
                Pixmap frame = new Pixmap(sheet.frameWidth(), sheet.frameHeight(), Pixmap.Format.RGBA8888);
                frame.setBlending(Pixmap.Blending.None);
                frame.drawPixmap(image, 0, 0, column * sheet.frameWidth(), row * sheet.frameHeight(),
                        sheet.frameWidth(), sheet.frameHeight());
                packer.pack(name(sheet, column, row), frame);
                frame.dispose();
            }
        }
        image.dispose();
    }

    private TextureRegion[][] regions(PixmapPacker packer, SpriteSheet sheet) {
        TextureRegion[][] result = new TextureRegion[sheet.rows()][sheet.columns()];
        for (int row = 0; row < sheet.rows(); row++) {
            for (int column = 0; column < sheet.columns(); column++) {
                result[row][column] = region(packer.getRect(name(sheet, column, row)));
            }
        }
        return result;
    }

    private TextureRegion region(PixmapPackerRectangle place) {
        return new TextureRegion(texture, place.getX(), place.getY(), place.getWidth(), place.getHeight());
    }

    private static String name(SpriteSheet sheet, int column, int row) {
        return sheet.name() + "/" + column + "/" + row;
    }

    private static Pixmap ellipse() {
        Pixmap pixmap = new Pixmap(BLOB_WIDTH, BLOB_HEIGHT, Pixmap.Format.RGBA8888);
        for (int y = 0; y < BLOB_HEIGHT; y++) {
            for (int x = 0; x < BLOB_WIDTH; x++) {
                if (Math.hypot((x + 0.5) / BLOB_WIDTH * 2 - 1, (y + 0.5) / BLOB_HEIGHT * 2 - 1) < 1) {
                    pixmap.drawPixel(x, y, 0xffffffff);
                }
            }
        }
        return pixmap;
    }

    @Override
    public void dispose() {
        texture.dispose();
    }
}
