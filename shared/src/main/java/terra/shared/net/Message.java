package terra.shared.net;

import java.util.List;

import terra.shared.entity.EnemyState;
import terra.shared.entity.PlayerInput;
import terra.shared.entity.PlayerState;
import terra.shared.entity.ProjectileState;
import terra.shared.world.TileType;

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
     * {@code visit} ist die Nummer aus {@link EnterArea}, Eingaben für einen verlassenen Ort verfallen.
     */
    record Inputs(int visit, int snapshotTick, List<Input> inputs) implements FromClient {
        public Inputs {
            inputs = List.copyOf(inputs);
        }
    }

    /** Bitte um den Aufbruch zu einem Knoten der Weltkarte, nur am Portal der Basis möglich. */
    record StartDungeon(int node) implements FromClient {
    }

    /** Antwort auf die laufende Bereit-Abfrage. Ein Nein beendet sie für alle. */
    record Answer(boolean ready) implements FromClient {
    }

    /** Zeigt der Gruppe in der Basis einen Knoten auf der Weltkarte. */
    record PingNode(int node) implements FromClient {
    }

    /**
     * Aufnahme ins Spiel, danach folgt {@link EnterArea}. Die Weltkarte erzeugt der Empfänger selbst und
     * vergleicht die Prüfsumme.
     */
    record Welcome(int playerId, long worldSeed, int worldMapChecksum) implements FromServer {
    }

    /**
     * Der Empfänger ist jetzt an einem anderen Ort. Er erzeugt die Karte selbst und vergleicht die Prüfsumme.
     *
     * @param visit zählt die Ortswechsel des Empfängers, damit verspätete UDP-Pakete auffallen
     * @param node  Knoten der Weltkarte mit dem Dungeon oder 0 für die Basis
     */
    record EnterArea(int visit, int node, int mapChecksum, PlayerState state) implements FromServer {
    }

    /** Ein Tile am Ort des Empfängers hat sich geändert, zum Beispiel ein Tor oder die eigene Truhe. */
    record TileChanged(int x, int y, TileType type) implements FromServer {
    }

    /**
     * Fortschritt der Welt, dazu gehören die {@link NodesCompleted geschafften Knoten}.
     *
     * @param freeLevel  bis zu diesem Level sind alle Knoten offen, auch ohne geschaffte Nachbarn
     * @param activeNode Knoten, in dessen Dungeon die Gruppe gerade ist, sonst 0
     */
    record Progress(int freeLevel, int activeNode) implements FromServer {
    }

    /** Weitere geschaffte Knoten. Nach dem Beitritt kommen alle bisherigen, wenn nötig in mehreren Nachrichten. */
    record NodesCompleted(List<Integer> nodes) implements FromServer {
        public NodesCompleted {
            nodes = List.copyOf(nodes);
        }
    }

    /** Ein Spieler zeigt auf einen Knoten der Weltkarte. */
    record NodePinged(int playerId, int node) implements FromServer {
    }

    /**
     * Stand der Bereit-Abfrage.
     *
     * @param node       Ziel auf der Weltkarte oder 0 für die Rückkehr zur Basis
     * @param starterId  Spieler, der gefragt hat
     * @param endTick    Server-Tick, zu dem die Abfrage verfällt, 0 = keine Abfrage mehr
     * @param readySlots ein Bit je Platz der Spieler, die schon bereit sind
     */
    record ReadyCheck(int node, int starterId, int endTick, int readySlots) implements FromServer {
        public static final ReadyCheck NONE = new ReadyCheck(0, 0, 0, 0);

        public boolean isRunning() {
            return endTick > 0;
        }

        public boolean isReady(int slot) {
            return (readySlots >> slot & 1) == 1;
        }
    }

    /** Auswertung nach einem Dungeon. {@code chests} zählt nur die vom Empfänger geöffneten Truhen. */
    record DungeonEnded(DungeonResult result, int node, int seconds, int kills, int chests, int allChests)
            implements FromServer {
    }

    /** Ein Spieler ist im Spiel, auch der Empfänger selbst. {@code slot} (0 bis 3) bestimmt die Farbe. */
    record PlayerJoined(int playerId, int slot, String name) implements FromServer {
    }

    record PlayerLeft(int playerId) implements FromServer {
    }

    /**
     * Zustand zu einem Server-Tick, mit der letzten verrechneten Eingabe des Empfängers. Enthält nur
     * die Unterschiede zum Update {@code baseTick}, das der Empfänger bestätigt hat (0 = leerer Stand).
     * {@code visit} ist die Nummer aus {@link EnterArea}.
     */
    record Snapshot(int visit, int tick, int baseTick, int lastInputSequence, Delta<PlayerState> players,
                    Delta<EnemyState> enemies, Delta<ProjectileState> projectiles) implements FromServer {
        public static Snapshot between(int visit, int baseTick, WorldState base, int tick, WorldState current,
                                       int lastInputSequence) {
            return new Snapshot(visit, tick, baseTick, lastInputSequence, Delta.between(base.players(), current.players()),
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
