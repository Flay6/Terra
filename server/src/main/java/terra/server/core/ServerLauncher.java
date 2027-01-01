package terra.server.core;

import java.io.IOException;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Scanner;
import java.util.concurrent.ThreadLocalRandom;

import terra.server.save.SaveException;
import terra.server.save.WorldFolder;
import terra.server.save.Worlds;
import terra.shared.data.GameData;
import terra.shared.net.LocalAddresses;
import terra.shared.net.MessageCodec;
import terra.shared.net.ServerAddress;

/**
 * Startpunkt des Servers ohne Grafik. Optionen: {@code --port=<Zahl>}, {@code --world=<Name>} für die
 * gespeicherte Welt und {@code --home=<Ordner>} für ihren Ort. Nur für eine neue Welt gelten
 * {@code --seed=<Zahl>} und {@code --level=<Zahl>}: Bis zu diesem Level ist auf der Weltkarte alles offen.
 */
public final class ServerLauncher {
    private static final String PORT_OPTION = "--port=";
    private static final String SEED_OPTION = "--seed=";
    private static final String LEVEL_OPTION = "--level=";
    private static final String WORLD_OPTION = "--world=";
    private static final String HOME_OPTION = "--home=";
    private static final String DEFAULT_WORLD = "server";

    record Options(int port, long seed, int level, String world, Path home) {
        static Options parse(String[] args) {
            int port = ServerAddress.DEFAULT_PORT;
            long seed = ThreadLocalRandom.current().nextInt(1, Integer.MAX_VALUE);
            int level = 1;
            String world = DEFAULT_WORLD;
            Path home = Worlds.defaultHome();
            for (String argument : args) {
                if (argument.startsWith(PORT_OPTION)) {
                    port = ServerAddress.parsePort(argument.substring(PORT_OPTION.length()));
                } else if (argument.startsWith(SEED_OPTION)) {
                    String value = argument.substring(SEED_OPTION.length());
                    try {
                        seed = Long.parseLong(value);
                    } catch (NumberFormatException e) {
                        throw new IllegalArgumentException("Seed muss eine ganze Zahl sein: " + value, e);
                    }
                } else if (argument.startsWith(LEVEL_OPTION)) {
                    level = MessageCodec.parseLevel(argument.substring(LEVEL_OPTION.length()));
                } else if (argument.startsWith(WORLD_OPTION)) {
                    world = argument.substring(WORLD_OPTION.length());
                    if (!Worlds.isValidId(world)) {
                        throw new IllegalArgumentException(
                                "Name der Welt darf nur aus a-z, 0-9 und - bestehen: " + world);
                    }
                } else if (argument.startsWith(HOME_OPTION)) {
                    home = parseHome(argument.substring(HOME_OPTION.length()));
                } else {
                    throw new IllegalArgumentException("Unbekannte Option: " + argument
                            + " (erlaubt: --port=<Zahl>, --world=<Name>, --home=<Ordner>, --seed=<Zahl>,"
                            + " --level=<Zahl>)");
                }
            }
            return new Options(port, seed, level, world, home);
        }
    }

    /** Liest den Spielordner aus einer Startoption. */
    public static Path parseHome(String value) {
        try {
            if (!value.isBlank()) {
                return Path.of(value).toAbsolutePath();
            }
        } catch (InvalidPathException e) {
            // Die Meldung unten gilt für beides.
        }
        throw new IllegalArgumentException("Ungültiger Ordner: " + value);
    }

    private ServerLauncher() {
    }

    public static void main(String[] args) throws InterruptedException {
        Options options;
        try {
            options = Options.parse(args);
        } catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
            System.exit(2);
            return;
        }
        GameData data = GameData.load();
        WorldFolder folder;
        try {
            folder = new Worlds(options.home()).open(options.world(),
                    GameServer.newWorld(options.seed(), data, options.level()));
        } catch (SaveException e) {
            System.err.println("Welt " + options.world() + " lässt sich nicht öffnen: " + switch (e.problem()) {
                case IN_USE -> "Sie ist schon geöffnet.";
                case NEWER_VERSION -> "Sie stammt aus einer neueren Version.";
                case BROKEN -> "Die Dateien sind beschädigt.";
                case NO_ACCESS -> "Kein Zugriff auf den Ordner.";
            } + " (" + e.getMessage() + ")");
            System.exit(1);
            return;
        }
        LocalServer server;
        try {
            server = LocalServer.host(new GameServer(data, folder.world(), folder), options.port());
        } catch (IOException e) {
            System.err.println("Port " + options.port() + " ist belegt oder nicht erlaubt.");
            System.exit(1);
            return;
        }
        Runtime.getRuntime().addShutdownHook(new Thread(server::close, "terra-shutdown"));
        System.out.println("Terra-Server läuft auf " + new ServerAddress(LocalAddresses.find(), server.port())
                + " mit der Welt " + options.world() + " (Seed " + folder.world().seed() + "). Beenden mit \"stop\" oder Strg+C.");
        Thread console = new Thread(() -> readConsole(server), "terra-console");
        console.setDaemon(true);
        console.start();
        while (server.isRunning()) {
            Thread.sleep(200);
        }
    }

    /** Ohne Konsole (z. B. in Docker) endet die Schleife sofort und der Server läuft weiter. */
    private static void readConsole(LocalServer server) {
        Scanner scanner = new Scanner(System.in);
        while (scanner.hasNextLine()) {
            if (scanner.nextLine().strip().equalsIgnoreCase("stop")) {
                server.close();
                return;
            }
        }
    }
}
