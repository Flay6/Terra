package terra.shared.net;

import java.util.List;

import terra.shared.entity.PlayerState;

/** Alle Nachrichten zwischen Client und Server. */
public sealed interface Message {
    /** Nachrichten, die nur ein Client senden darf. */
    sealed interface FromClient extends Message {
    }

    /** Nachrichten, die nur der Server senden darf. */
    sealed interface FromServer extends Message {
    }

    /** Erste Nachricht jeder Verbindung. */
    record Hello(int protocolVersion) implements FromClient {
    }

    /** Eingabe eines Client-Ticks. Die Nummer beginnt bei 1 und steigt immer. */
    record Input(int sequence, int buttons) implements FromClient {
    }

    /** Aufnahme ins Spiel. Der Client erzeugt die Karte aus dem Seed und vergleicht die Prüfsumme. */
    record Welcome(int playerId, long worldSeed, int mapChecksum, PlayerState state) implements FromServer {
    }

    /** Zustand zu einem Server-Tick, mit der letzten verrechneten Eingabe des Empfängers. */
    record Snapshot(int tick, int lastInputSequence, List<PlayerEntry> players) implements FromServer {
        public Snapshot {
            players = List.copyOf(players);
        }
    }

    record PlayerEntry(int playerId, PlayerState state) {
    }

    record Disconnect(DisconnectReason reason) implements FromServer {
    }
}
