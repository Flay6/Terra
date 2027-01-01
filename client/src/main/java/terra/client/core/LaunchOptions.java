package terra.client.core;

import java.nio.file.Path;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import terra.client.render.Quality;
import terra.client.ui.WorldMenu;
import terra.server.save.Worlds;
import terra.shared.net.MessageCodec;
import terra.shared.net.PlayerNames;
import terra.shared.net.ServerAddress;

/**
 * Startoptionen des Clients. Ohne Modus erscheint das Startmenü.
 *
 * @param address Server beim Beitreten, sonst nur Vorgabe für das Menü
 * @param port    Port beim Hosten
 * @param seed    Seed einer neuen Welt oder {@code null} für einen zufälligen
 * @param level   bis zu diesem Level ist auf der Weltkarte alles offen (Einzelspieler und Hosten)
 * @param home    Ordner mit Kennung und Spielständen
 * @param world   Platz der Welt, mit der es direkt losgeht, 0 = ohne Speichern
 * @param window    Fensterlage oder {@code null} für die Vorgabe
 * @param quality   Grafikstufe beim Start
 * @param benchmark Ordner für Messwerte und Bilder oder {@code null} für ein normales Spiel
 */
record LaunchOptions(Mode mode, ServerAddress address, int port, Long seed, int level, String name, Path home,
                     int world, Window window, Quality quality, Path benchmark) {
    static final String USAGE = """
            Erlaubte Optionen:
              --single             direkt in den Einzelspieler, ohne --world wird nichts gespeichert
              --host[=<Port>]      direkt hosten (Standardport 47800), ohne --world wird nichts gespeichert
              --join=<IP[:Port]>   direkt beitreten
              --world=<1-5>        mit --single oder --host diese Welt laden oder dort eine neue beginnen
              --seed=<Zahl>        feste Karte für neue Welten
              --level=<Zahl>       Weltkarte neuer Welten bis zu diesem Level freischalten
              --home=<Ordner>      Ordner für Kennung und Spielstände (sonst .terra im Benutzerordner)
              --name=<Name>        Spielername
              --window=<Breite>x<Höhe>+<X>+<Y>
              --quality=<Stufe>    Grafikstufe low, medium oder high
              --benchmark=<Ordner> Grafik messen, Bilder speichern und beenden (sonst Einzelspieler, auch mit --join)""";
    private static final Pattern WINDOW = Pattern.compile("(\\d{1,5})x(\\d{1,5})\\+(\\d{1,5})\\+(\\d{1,5})");

    enum Mode {
        MENU,
        SINGLE,
        HOST,
        JOIN
    }

    record Window(int width, int height, int x, int y) {
    }

    static LaunchOptions parse(String[] args) {
        Mode mode = Mode.MENU;
        ServerAddress address = new ServerAddress("127.0.0.1", ServerAddress.DEFAULT_PORT);
        int port = ServerAddress.DEFAULT_PORT;
        Long seed = null;
        int level = 1;
        String name = PlayerNames.DEFAULT;
        Path home = Worlds.defaultHome();
        int world = 0;
        Window window = null;
        Quality quality = Quality.HIGH;
        Path benchmark = null;
        for (String argument : args) {
            int equals = argument.indexOf('=');
            String option = equals < 0 ? argument : argument.substring(0, equals);
            String value = equals < 0 ? null : argument.substring(equals + 1);
            switch (option) {
                case "--single" -> mode = choose(mode, Mode.SINGLE);
                case "--host" -> {
                    mode = choose(mode, Mode.HOST);
                    port = value == null ? port : ServerAddress.parsePort(value);
                }
                case "--join" -> {
                    mode = choose(mode, Mode.JOIN);
                    address = ServerAddress.parse(required(option, value));
                }
                case "--seed" -> seed = parseSeed(required(option, value));
                case "--level" -> level = MessageCodec.parseLevel(required(option, value));
                case "--name" -> name = parseName(required(option, value));
                case "--home" -> home = Path.of(required(option, value));
                case "--world" -> world = parseWorld(required(option, value));
                case "--window" -> window = parseWindow(required(option, value));
                case "--quality" -> quality = parseQuality(required(option, value));
                case "--benchmark" -> benchmark = Path.of(required(option, value));
                default -> throw new IllegalArgumentException("Unbekannte Option: " + argument + "\n" + USAGE);
            }
        }
        if (world != 0 && mode != Mode.SINGLE && mode != Mode.HOST) {
            throw new IllegalArgumentException("--world geht nur zusammen mit --single oder --host.");
        }
        if (benchmark != null && mode == Mode.MENU) {
            mode = Mode.SINGLE;
        }
        return new LaunchOptions(mode, address, port, seed, level, name, home, world, window, quality, benchmark);
    }

    private static Mode choose(Mode current, Mode wanted) {
        if (current != Mode.MENU) {
            throw new IllegalArgumentException("Nur eine der Optionen --single, --host und --join ist erlaubt.");
        }
        return wanted;
    }

    private static String required(String option, String value) {
        if (value == null) {
            throw new IllegalArgumentException(option + " braucht einen Wert.\n" + USAGE);
        }
        return value;
    }

    private static long parseSeed(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Seed muss eine ganze Zahl sein: " + value, e);
        }
    }

    private static int parseWorld(String value) {
        if (!value.matches("[1-" + WorldMenu.SLOTS + "]")) {
            throw new IllegalArgumentException("Ungültige Welt: " + value + " (1 bis " + WorldMenu.SLOTS + ")");
        }
        return Integer.parseInt(value);
    }

    private static String parseName(String value) {
        if (!PlayerNames.isValid(value)) {
            throw new IllegalArgumentException("Ungültiger Name: " + value + " (1 bis " + PlayerNames.MAX_LENGTH
                    + " Buchstaben, Ziffern, Leerzeichen oder . _ -)");
        }
        return value;
    }

    private static Quality parseQuality(String value) {
        try {
            return Quality.valueOf(value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unbekannte Grafikstufe: " + value + " (low, medium oder high)", e);
        }
    }

    private static Window parseWindow(String value) {
        Matcher matcher = WINDOW.matcher(value);
        if (!matcher.matches()) {
            throw new IllegalArgumentException("Ungültige Fensterlage: " + value + " (Beispiel: 640x360+20+40)");
        }
        return new Window(Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)),
                Integer.parseInt(matcher.group(3)), Integer.parseInt(matcher.group(4)));
    }
}
