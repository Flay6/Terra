package terra.server.core;

import java.io.IOException;
import java.util.Scanner;
import java.util.concurrent.ThreadLocalRandom;

import terra.shared.data.GameData;
import terra.shared.net.LocalAddresses;
import terra.shared.net.MessageCodec;
import terra.shared.net.ServerAddress;

/**
 * Startpunkt des Servers ohne Grafik. Optionen: {@code --port=<Zahl>}, {@code --seed=<Zahl>} und
 * {@code --level=<Zahl>}: Bis zu diesem Level ist auf der Weltkarte alles offen.
 */
public final class ServerLauncher {
    private static final String PORT_OPTION = "--port=";
    private static final String SEED_OPTION = "--seed=";
    private static final String LEVEL_OPTION = "--level=";

    record Options(int port, long seed, int level) {
        static Options parse(String[] args) {
            int port = ServerAddress.DEFAULT_PORT;
            long seed = ThreadLocalRandom.current().nextInt(1, Integer.MAX_VALUE);
            int level = 1;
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
                } else {
                    throw new IllegalArgumentException("Unbekannte Option: " + argument
                            + " (erlaubt: --port=<Zahl>, --seed=<Zahl>, --level=<Zahl>)");
                }
            }
            return new Options(port, seed, level);
        }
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
        LocalServer server;
        try {
            server = LocalServer.host(options.seed(), GameData.load(), options.level(), options.port());
        } catch (IOException e) {
            System.err.println("Port " + options.port() + " ist belegt oder nicht erlaubt.");
            System.exit(1);
            return;
        }
        Runtime.getRuntime().addShutdownHook(new Thread(server::close, "terra-shutdown"));
        System.out.println("Terra-Server läuft auf " + new ServerAddress(LocalAddresses.find(), server.port())
                + " mit Seed " + options.seed() + ". Beenden mit \"stop\" oder Strg+C.");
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
