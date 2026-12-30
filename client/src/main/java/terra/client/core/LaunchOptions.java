package terra.client.core;

import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import terra.shared.net.PlayerNames;
import terra.shared.net.ServerAddress;

/**
 * Startoptionen des Clients. Ohne Modus erscheint das Startmenü.
 *
 * @param address Server beim Beitreten, sonst nur Vorgabe für das Menü
 * @param port    Port beim Hosten
 * @param window  Fensterlage oder {@code null} für die Vorgabe
 */
record LaunchOptions(Mode mode, ServerAddress address, int port, long seed, String name, Window window) {
    static final String USAGE = """
            Erlaubte Optionen:
              --single             direkt in den Einzelspieler
              --host[=<Port>]      direkt hosten (Standardport 47800)
              --join=<IP[:Port]>   direkt beitreten
              --seed=<Zahl>        feste Karte (Einzelspieler und Hosten)
              --name=<Name>        Spielername
              --window=<Breite>x<Höhe>+<X>+<Y>""";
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
        long seed = ThreadLocalRandom.current().nextInt(1, Integer.MAX_VALUE);
        String name = PlayerNames.DEFAULT;
        Window window = null;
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
                case "--name" -> name = parseName(required(option, value));
                case "--window" -> window = parseWindow(required(option, value));
                default -> throw new IllegalArgumentException("Unbekannte Option: " + argument + "\n" + USAGE);
            }
        }
        return new LaunchOptions(mode, address, port, seed, name, window);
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

    private static String parseName(String value) {
        if (!PlayerNames.isValid(value)) {
            throw new IllegalArgumentException("Ungültiger Name: " + value + " (1 bis " + PlayerNames.MAX_LENGTH
                    + " Buchstaben, Ziffern, Leerzeichen oder . _ -)");
        }
        return value;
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
