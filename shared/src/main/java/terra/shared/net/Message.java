package terra.shared.net;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import terra.shared.entity.PlayerState;

/** Alle Nachrichten zwischen Client und Server. */
public sealed interface Message {
    /** Nachrichten, die nur ein Client senden darf. */
    sealed interface FromClient extends Message {
    }

    /** Nachrichten, die nur der Server senden darf. */
    sealed interface FromServer extends Message {
    }

    /** Erste Nachricht jeder Verbindung. Weicht die Version ab, sind die übrigen Felder leer. */
    record Hello(int protocolVersion, int dataChecksum, String name) implements FromClient {
    }

    /** Eingabe eines Client-Ticks. Die Nummer beginnt bei 1 und steigt immer. */
    record Input(int sequence, int buttons) {
    }

    /**
     * Alle noch unbestätigten Eingaben mit lückenlosen Nummern. Die Wiederholung gleicht verlorene
     * Pakete aus. {@code snapshotTick} bestätigt das neueste empfangene Zustandsupdate, 0 = keines.
     */
    record Inputs(int snapshotTick, List<Input> inputs) implements FromClient {
        public Inputs {
            inputs = List.copyOf(inputs);
        }
    }

    /** Aufnahme ins Spiel. Der Client erzeugt die Karte aus dem Seed und vergleicht die Prüfsumme. */
    record Welcome(int playerId, long worldSeed, int mapChecksum, PlayerState state) implements FromServer {
    }

    /** Ein Spieler ist im Spiel, auch der Empfänger selbst. {@code slot} (0 bis 3) bestimmt die Farbe. */
    record PlayerJoined(int playerId, int slot, String name) implements FromServer {
    }

    record PlayerLeft(int playerId) implements FromServer {
    }

    /**
     * Zustand zu einem Server-Tick, mit der letzten verrechneten Eingabe des Empfängers. Enthält nur
     * die Unterschiede zum Update {@code baseTick}, das der Empfänger bestätigt hat (0 = leerer Stand).
     */
    record Snapshot(int tick, int baseTick, int lastInputSequence, List<PlayerEntry> changed, List<Integer> removed)
            implements FromServer {
        public Snapshot {
            changed = List.copyOf(changed);
            removed = List.copyOf(removed);
        }

        public static Snapshot between(int baseTick, Map<Integer, PlayerState> base,
                                       int tick, Map<Integer, PlayerState> current, int lastInputSequence) {
            List<PlayerEntry> changed = current.entrySet().stream()
                    .filter(entry -> !entry.getValue().equals(base.get(entry.getKey())))
                    .map(entry -> new PlayerEntry(entry.getKey(), entry.getValue()))
                    .toList();
            Set<Integer> present = current.keySet();
            List<Integer> removed = base.keySet().stream().filter(id -> !present.contains(id)).toList();
            return new Snapshot(tick, baseTick, lastInputSequence, changed, removed);
        }

        /** Stellt den vollständigen Stand wieder her. */
        public Map<Integer, PlayerState> applyTo(Map<Integer, PlayerState> base) {
            Map<Integer, PlayerState> result = new TreeMap<>(base);
            removed.forEach(result::remove);
            changed.forEach(entry -> result.put(entry.playerId(), entry.state()));
            return result;
        }
    }

    record PlayerEntry(int playerId, PlayerState state) {
    }

    record Disconnect(DisconnectReason reason) implements FromServer {
    }
}
