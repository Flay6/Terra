package terra.client.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;

import terra.shared.net.PlayerNames;

/** Einfaches Startmenü mit zwei Eingabefeldern. Bedienung mit Pfeiltasten und Enter oder mit der Maus. */
public final class MainMenu implements Menu {
    public enum Item {
        NAME(true),
        SINGLE(false),
        HOST(false),
        ADDRESS(true),
        JOIN(false);

        private final boolean field;

        Item(boolean field) {
            this.field = field;
        }

        public boolean isField() {
            return field;
        }
    }

    private static final int MAX_ADDRESS_LENGTH = 60;
    private static final int TITLE_TOP = 310;
    private static final int FIRST_TOP = 250;
    private static final int SPACING = 26;
    private static final int TEXT_HEIGHT = 16;
    private static final int MESSAGE_TOP = 105;

    private String name;
    private String address;
    private String message = "";
    private Item selected = Item.SINGLE;

    public MainMenu(String name, String address) {
        this.name = name;
        this.address = address;
    }

    public String name() {
        return name.strip();
    }

    public String address() {
        return address;
    }

    public Item selected() {
        return selected;
    }

    /** Fehlermeldung unter dem Menü, leer für keine. */
    public void showMessage(String text) {
        message = text;
    }

    @Override
    public void move(int step) {
        selected = Item.values()[Math.floorMod(selected.ordinal() + step, Item.values().length)];
    }

    /** Fügt getippten oder eingefügten Text in das gewählte Feld ein, unpassende Zeichen entfallen. */
    public void type(String text) {
        for (char character : text.toCharArray()) {
            if (selected == Item.NAME && name.length() < PlayerNames.MAX_LENGTH
                    && (character == ' ' || PlayerNames.isValid(String.valueOf(character)))) {
                name += character;
            } else if (selected == Item.ADDRESS && address.length() < MAX_ADDRESS_LENGTH
                    && character > ' ' && character < 127) {
                address += character;
            }
        }
    }

    @Override
    public void backspace() {
        if (selected == Item.NAME) {
            name = shorten(name);
        } else if (selected == Item.ADDRESS) {
            address = shorten(address);
        }
    }

    /** Wählt den Eintrag an dieser Höhe (y nach oben, Pixel des internen Bildes) und meldet, ob dort einer steht. */
    public boolean selectAt(int y) {
        for (Item item : Item.values()) {
            int top = top(item);
            if (y <= top + (SPACING - TEXT_HEIGHT) / 2 && y > top - SPACING + (SPACING - TEXT_HEIGHT) / 2) {
                selected = item;
                return true;
            }
        }
        return false;
    }

    public void draw(Overlay overlay, Batch batch, Texts texts) {
        overlay.drawLine(batch, "T E R R A", TITLE_TOP, Color.GOLD);
        for (Item item : Item.values()) {
            String label = switch (item) {
                case NAME -> texts.get("menu.name", field(item, name));
                case SINGLE -> texts.get("menu.single");
                case HOST -> texts.get("menu.host");
                case ADDRESS -> texts.get("menu.address", field(item, address));
                case JOIN -> texts.get("menu.join");
            };
            overlay.drawLine(batch, item == selected ? "> " + label + " <" : label, top(item),
                    item == selected ? Color.GOLD : Color.WHITE);
        }
        overlay.drawLine(batch, message, MESSAGE_TOP, Color.SALMON);
        overlay.drawBottom(batch, texts.get("hint.menu"));
    }

    private String field(Item item, String value) {
        return item == selected ? value + "_" : value;
    }

    private static int top(Item item) {
        return FIRST_TOP - item.ordinal() * SPACING;
    }

    private static String shorten(String text) {
        return text.isEmpty() ? text : text.substring(0, text.length() - 1);
    }
}
