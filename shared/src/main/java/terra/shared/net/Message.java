package terra.shared.net;

import java.util.List;

import terra.shared.entity.EnemyState;
import terra.shared.entity.PlayerInput;
import terra.shared.entity.PlayerState;
import terra.shared.entity.ProjectileState;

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
    record Input(int sequence, PlayerInput keys) {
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
    record Snapshot(int tick, int baseTick, int lastInputSequence, Delta<PlayerState> players,
                    Delta<EnemyState> enemies, Delta<ProjectileState> projectiles) implements FromServer {
        public static Snapshot between(int baseTick, WorldState base, int tick, WorldState current,
                                       int lastInputSequence) {
            return new Snapshot(tick, baseTick, lastInputSequence, Delta.between(base.players(), current.players()),
                    Delta.between(base.enemies(), current.enemies()),
                    Delta.between(base.projectiles(), current.projectiles()));
        }

        /** Stellt den vollständigen Stand wieder her. */
        public WorldState applyTo(WorldState base) {
            return new WorldState(players.applyTo(base.players()), enemies.applyTo(base.enemies()),
                    projectiles.applyTo(base.projectiles()));
        }
    }

    /**
     * Ein Treffer, für Schadenszahlen und Trefferwirkung. Das neue Leben steht im nächsten Zustandsupdate.
     *
     * @param onEnemy  Gegner oder Spieler getroffen
     * @param targetId Nummer des Getroffenen
     * @param sourceId Spieler, der getroffen hat, 0 bei Gegnern
     * @param lethal   besiegt oder kampfunfähig
     */
    record Hit(boolean onEnemy, int targetId, int sourceId, float x, float y, float amount, boolean critical,
               boolean lethal) implements FromServer {
    }

    record Disconnect(DisconnectReason reason) implements FromServer {
    }
}
