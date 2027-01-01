package terra.client.net;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import terra.shared.base.BaseRules;
import terra.shared.base.BaseState;
import terra.shared.base.BuildingType;
import terra.shared.base.Resource;
import terra.shared.base.Resources;
import terra.shared.combat.Balancing;
import terra.shared.combat.HitTest;
import terra.shared.core.GameConstants;
import terra.shared.data.AttackConfig;
import terra.shared.data.GameData;
import terra.shared.dungeon.Dungeon;
import terra.shared.dungeon.DungeonGenerator;
import terra.shared.dungeon.Usable;
import terra.shared.entity.EnemyState;
import terra.shared.entity.PlayerInput;
import terra.shared.entity.PlayerMovement;
import terra.shared.entity.PlayerState;
import terra.shared.entity.PlayerStats;
import terra.shared.entity.ProjectileState;
import terra.shared.entity.Spectating;
import terra.shared.net.Connection;
import terra.shared.net.DisconnectReason;
import terra.shared.net.Message;
import terra.shared.net.MessageCodec;
import terra.shared.net.ProtocolException;
import terra.shared.net.WorldState;
import terra.shared.world.BaseMapGenerator;
import terra.shared.world.MapNode;
import terra.shared.world.MapProgress;
import terra.shared.world.Pathfinder.Tile;
import terra.shared.world.TileMap;
import terra.shared.world.TileType;
import terra.shared.world.WorldMap;

/** Spielsitzung aus Sicht des Clients, ohne Grafik und damit testbar. */
public final class GameClient {
    public enum Status {
        CONNECTING,
        PLAYING,
        FAILED
    }

    public enum Failure {
        WRONG_VERSION,
        MAP_MISMATCH,
        INVALID_MESSAGE,
        SERVER_CLOSED,
        SERVER_ERROR,
        SERVER_FULL,
        WRONG_DATA,
        TOO_MANY_MESSAGES,
        LOGIN_TIMEOUT,
        ALREADY_ONLINE,
        WRONG_IDENTITY,
        SAVE_BROKEN,
        UNREACHABLE,
        CONNECTION_LOST
    }

    /** Figur eines Mitspielers, so wie sie jetzt zu zeichnen ist. */
    public record RemotePlayer(Message.PlayerJoined info, PlayerState state) {
    }

    /**
     * Gegner, so wie er jetzt zu zeichnen ist.
     *
     * @param actionTicks Dauer der Aktion bis zu dem Moment, in dem die eigene Eingabe beim Server wirkt.
     *                    Eine Ankündigung läuft dadurch auch bei hohem Ping genau dann ab, wenn es zählt.
     */
    public record RemoteEnemy(int id, EnemyState state, float actionTicks) {
    }

    /** Ein Spieler zeigt gerade auf diesen Knoten der Weltkarte. */
    public record MapPing(Message.PlayerJoined player, int node) {
    }

    private record TimedPing(int node, long endTick) {
    }

    /** So lange bleibt eine Markierung auf der Weltkarte stehen. */
    private static final int PING_TICKS = 8 * GameConstants.TICKS_PER_SECOND;
    /** Jedes Paket enthält die Eingaben von zwei Ticks neu, dazu alle noch unbestätigten. */
    private static final int INPUT_INTERVAL_TICKS = 2;
    /** So alt darf der Stand höchstens sein, auf den sich ein Zustandsupdate bezieht. */
    private static final int SNAPSHOT_HISTORY_TICKS = 120;
    private static final int SLOT_UNKNOWN = -2;

    private final Connection connection;
    private final GameData data;
    private final Identity identity;
    private final Balancing balancing;
    private final BaseRules rules;
    private Status status = Status.CONNECTING;
    private Failure failure;
    private int playerId;
    private long worldSeed;
    private TileMap map;
    /** {@code null} in der Basis. */
    private Dungeon dungeon;
    private int visit;
    private Message.Progress progress = new Message.Progress(1, MapNode.BASE);
    private WorldMap worldMap;
    private MapProgress mapProgress = new MapProgress(1);
    /** Letzte Markierung je Spieler. */
    private final Map<Integer, TimedPing> pings = new TreeMap<>();
    private Message.ReadyCheck readyCheck = Message.ReadyCheck.NONE;
    private Message.DungeonEnded lastResult;
    private BaseState base;
    private PlayerStats stats;
    private Message.Purse purse = Message.Purse.EMPTY;
    /** Im laufenden Dungeon gesammelt, gehört der ganzen Gruppe. */
    private Resources haul = Resources.NONE;
    private final List<Message.Loot> loot = new ArrayList<>();
    /** Ergebnis des letzten Speicherns oder {@code null}, wenn es schon abgeholt ist. */
    private Boolean saved;
    private final List<Message.TileChanged> tileChanges = new ArrayList<>();
    private Prediction prediction;
    private final Map<Integer, Message.PlayerJoined> players = new TreeMap<>();
    private final Map<Integer, Interpolation<PlayerState>> others = new TreeMap<>();
    private final Map<Integer, Interpolation<EnemyState>> enemies = new TreeMap<>();
    private Shots shots;
    private final List<Message.Hit> hits = new ArrayList<>();
    private final TreeMap<Integer, WorldState> snapshots = new TreeMap<>();
    private final SnapshotClock clock = new SnapshotClock(SnapshotClock.DELAY_TICKS);
    /** Server-Tick, in dem eine eigene Eingabe verrechnet wird. */
    private SnapshotClock inputClock = new SnapshotClock(0);
    private PlayerMovement movement;
    private long ticks;
    private int lastServerTick;

    public GameClient(Connection connection, GameData data, String name, Identity identity) {
        this.connection = connection;
        this.data = data;
        this.identity = identity;
        this.balancing = new Balancing(data);
        this.rules = new BaseRules(balancing);
        this.base = balancing.newBase();
        this.stats = balancing.playerStats(base);
        this.shots = new Shots(data);
        send(new Message.Hello(MessageCodec.PROTOCOL_VERSION, data.checksum(), name, identity.id(),
                identity.publicKey()));
    }

    /** Verarbeitet empfangene Nachrichten und danach die Eingabe eines Ticks. */
    public void tick(PlayerInput input) {
        ticks++;
        boolean joined = status == Status.PLAYING;
        readMessages();
        if (status == Status.PLAYING) {
            if (!joined) {
                // Die Waffe steht erst jetzt fest, eine andere in der ersten Eingabe würde sie wechseln.
                input = new PlayerInput(0, 0, prediction.state().weapon(), 0);
            }
            int viewTick = (int) Math.max(0, Math.round(clock.playbackTick(ticks, 0)));
            prediction.tick(input.seenAt(viewTick));
            if (movement.isRelease(prediction.state())) {
                shots.release(movement.attackOf(prediction.state()), prediction.state(), prediction.lastSequence());
            }
            shots.tick(map, prediction.lastSequence(), inputTick(0), prediction.state(),
                    movement.isProtected(prediction.state()), enemies(0));
            if (ticks % INPUT_INTERVAL_TICKS == 0) {
                send(new Message.Inputs(visit, lastServerTick, prediction.unconfirmed()));
            }
        }
    }

    public void close() {
        connection.close();
    }

    public Status status() {
        return status;
    }

    /** Grund des Abbruchs, nur im Status {@link Status#FAILED} gesetzt. */
    public Failure failure() {
        return failure;
    }

    public long worldSeed() {
        return worldSeed;
    }

    /** Zählt die Ortswechsel. Ändert sich der Wert, gehört {@link #map} zu einem anderen Ort. */
    public int visit() {
        return visit;
    }

    /** Aktueller Dungeon oder {@code null} in der Basis. */
    public Dungeon dungeon() {
        return dungeon;
    }

    public Message.Progress progress() {
        return progress;
    }

    /** Weltkarte, ab Status {@link Status#PLAYING} gesetzt. */
    public WorldMap worldMap() {
        return worldMap;
    }

    /** Was auf der Weltkarte geschafft und offen ist, für alle Spieler gleich. */
    public MapProgress mapProgress() {
        return mapProgress;
    }

    /** Aktuelle Markierungen auf der Weltkarte, höchstens eine je Spieler. */
    public List<MapPing> pings() {
        return pings.entrySet().stream()
                .filter(entry -> entry.getValue().endTick() > ticks && players.containsKey(entry.getKey()))
                .map(entry -> new MapPing(players.get(entry.getKey()), entry.getValue().node())).toList();
    }

    /** Laufende Bereit-Abfrage oder {@link Message.ReadyCheck#NONE}. */
    public Message.ReadyCheck readyCheck() {
        return readyCheck;
    }

    /** Darf und muss dieser Spieler gerade noch antworten? */
    public boolean isAsked() {
        return readyCheck.isRunning() && self() != null && !readyCheck.isReady(self().slot())
                && readyCheck.node() == MapNode.BASE == (dungeon != null);
    }

    /** Auswertung des letzten Dungeons oder {@code null}. */
    public Message.DungeonEnded lastResult() {
        return lastResult;
    }

    /** Stand der gemeinsamen Basis. */
    public BaseState base() {
        return base;
    }

    /** Was in der Basis gerade möglich ist, nach denselben Regeln wie auf dem Server. */
    public BaseRules rules() {
        return rules;
    }

    public Balancing balancing() {
        return balancing;
    }

    /** Werte aller Figuren dieser Welt, sie wachsen mit der Basis. */
    public PlayerStats stats() {
        return stats;
    }

    /** Eigenes Gold und eigene Tränke. */
    public Message.Purse purse() {
        return purse;
    }

    /** Im laufenden Dungeon gesammelte Rohstoffe der Gruppe. */
    public Resources haul() {
        return haul;
    }

    /** Beute seit dem letzten Aufruf. */
    public List<Message.Loot> drainLoot() {
        List<Message.Loot> result = List.copyOf(loot);
        loot.clear();
        return result;
    }

    /** Ergebnis des letzten Speicherns auf dem Server, {@code null} ohne neues. */
    public Boolean pollSaved() {
        Boolean result = saved;
        saved = null;
        return result;
    }

    /** Gebäude der Basis, vor dem die eigene Figur steht, sonst {@code null}. */
    public BuildingType building() {
        if (dungeon != null || prediction == null || prediction.state().isOut() || isHelping()) {
            return null;
        }
        return BuildingType.near(map, prediction.state().x(), prediction.state().y());
    }

    /** Bittet um den nächsten Ausbau. Ob das geht, entscheidet der Server. */
    public void upgrade(BuildingType type) {
        if (base.level(type) < BuildingType.MAX_LEVEL) {
            request(new Message.Upgrade(type, base.level(type) + 1));
        }
    }

    public void trade(Resource resource, boolean buy) {
        request(new Message.Trade(resource, buy));
    }

    public void buyPotion() {
        request(new Message.BuyPotion());
    }

    public void drinkPotion() {
        if (purse.potions() > 0) {
            request(new Message.DrinkPotion());
        }
    }

    private void request(Message.FromClient message) {
        if (status == Status.PLAYING) {
            send(message);
        }
    }

    /** Geänderte Tiles seit dem letzten Aufruf, in {@link #map} schon eingetragen. */
    public List<Message.TileChanged> drainTileChanges() {
        List<Message.TileChanged> result = List.copyOf(tileChanges);
        tileChanges.clear();
        return result;
    }

    /** Bittet um den Aufbruch zu einem Knoten der Weltkarte. Ob das geht, entscheidet der Server. */
    public void requestDungeon(int node) {
        request(new Message.StartDungeon(node));
    }

    /** Zeigt der Gruppe einen Knoten der Weltkarte. */
    public void pingNode(int node) {
        request(new Message.PingNode(node));
    }

    /** Steht die eigene Figur am Portal der Basis? */
    public boolean isAtPortal() {
        Tile tile = dungeon == null ? usable() : null;
        return tile != null && map.get(tile.x(), tile.y()) == TileType.PORTAL;
    }

    public void answer(boolean ready) {
        if (isAsked()) {
            send(new Message.Answer(ready));
        }
    }

    /** Was die Taste zum Benutzen gerade auslöst. Hilfe für einen Mitspieler geht vor, dann {@code null}. */
    public Tile usable() {
        PlayerState state = prediction.state();
        return state.isOut() || isHelping() ? null : Usable.near(map, state.x(), state.y());
    }

    /** Liegt ein Mitspieler so nah, dass die Taste zum Benutzen ihm aufhilft? */
    private boolean isHelping() {
        PlayerState state = prediction.state();
        return others(0).stream().anyMatch(other -> other.state().isDowned()
                && HitTest.circles(other.state().x(), other.state().y(), state.x(), state.y(),
                data.player().recovery().reviveRange()));
    }

    /** Mitspieler, dem die ausgeschiedene eigene Figur zuschaut, sonst {@code null}. */
    public RemotePlayer watched(float alpha) {
        if (snapshots.isEmpty() || !prediction.state().isDead()) {
            return null;
        }
        int target = Spectating.target(snapshots.lastEntry().getValue().players());
        return others(alpha).stream().filter(other -> other.info().playerId() == target).findFirst().orElse(null);
    }

    /** Server-Tick, zu dem die eigene Eingabe wirkt. Danach richtet sich das Bild der Stacheln. */
    public int trapTick() {
        return (int) Math.max(0, Math.round(inputTick(0)));
    }

    /** Karte, ab Status {@link Status#PLAYING} gesetzt. */
    public TileMap map() {
        return map;
    }

    /** Eigene Figur, ab Status {@link Status#PLAYING} gesetzt. */
    public Prediction prediction() {
        return prediction;
    }

    public int lastServerTick() {
        return lastServerTick;
    }

    /** Eigener Eintrag in der Spielerliste, {@code null} kurz nach dem Beitritt. */
    public Message.PlayerJoined self() {
        return players.get(playerId);
    }

    public int playerCount() {
        return players.size();
    }

    /** Alle Mitspieler zum aktuellen Zeitpunkt, {@code alpha} ist der Anteil des angefangenen Ticks. */
    public List<RemotePlayer> others(float alpha) {
        double tick = clock.playbackTick(ticks, alpha);
        List<RemotePlayer> result = new ArrayList<>();
        others.forEach((id, interpolation) -> {
            Message.PlayerJoined info = players.get(id);
            // Zustände kommen über UDP und können die Vorstellung des Spielers überholen.
            if (info != null) {
                result.add(new RemotePlayer(info, interpolation.at(tick)));
            }
        });
        return result;
    }

    public List<RemoteEnemy> enemies(float alpha) {
        if (snapshots.isEmpty()) {
            return List.of();
        }
        double tick = clock.playbackTick(ticks, alpha);
        double now = inputTick(alpha);
        List<RemoteEnemy> result = new ArrayList<>();
        snapshots.lastEntry().getValue().enemies().forEach((id, latest) -> {
            EnemyState place = enemies.get(id).at(tick);
            result.add(new RemoteEnemy(id, new EnemyState(latest.type(), place.x(), place.y(), latest.aim(),
                    latest.action(), latest.actionStart(), latest.healthPercent()),
                    (float) Math.max(0, now - latest.actionStart())));
        });
        return result;
    }

    public List<Shots.Shot> shots(float alpha) {
        return shots.visible(prediction.lastSequence() - 1 + alpha, inputTick(alpha));
    }

    /** Treffer seit dem letzten Aufruf. */
    public List<Message.Hit> drainHits() {
        List<Message.Hit> result = List.copyOf(hits);
        hits.clear();
        return result;
    }

    /** Einschläge von Geschossen seit dem letzten Aufruf. */
    public List<Shots.Impact> drainImpacts() {
        return shots.drainImpacts();
    }

    /** Laufender Angriff der eigenen oder einer fremden Figur oder {@code null}. */
    public AttackConfig attackOf(PlayerState state) {
        return movement.attackOf(state);
    }

    public Connection.Link link() {
        return connection.link();
    }

    private void send(Message.FromClient message) {
        byte[] bytes = MessageCodec.encode(message);
        connection.send(bytes, MessageCodec.deliveryOf(bytes));
    }

    /** Server-Tick, in dem die gerade gezeigte eigene Figur beim Server ankommt. */
    private double inputTick(float alpha) {
        return inputClock.playbackTick(prediction.lastSequence() - 1, alpha);
    }

    private void readMessages() {
        while (status != Status.FAILED) {
            // Vor dem Lesen prüfen: Eine Abschiedsnachricht liegt beim Schließen schon in der Warteschlange.
            boolean open = connection.isOpen();
            byte[] bytes = connection.poll();
            if (bytes == null) {
                if (!open) {
                    fail(status == Status.CONNECTING ? Failure.UNREACHABLE : Failure.CONNECTION_LOST);
                }
                return;
            }
            try {
                handle(MessageCodec.decodeFromServer(bytes));
            } catch (ProtocolException e) {
                fail(Failure.INVALID_MESSAGE);
            }
        }
    }

    private void handle(Message.FromServer message) throws ProtocolException {
        switch (message) {
            case Message.Challenge challenge -> {
                if (playerId != 0) {
                    throw new ProtocolException("Unerwartete Prüfung");
                }
                send(identity.answer(challenge));
            }
            case Message.Welcome welcome -> start(welcome);
            case Message.BaseStatus now -> {
                base = now.base();
                stats = balancing.playerStats(base);
            }
            case Message.Purse now -> purse = now;
            case Message.Loot found -> {
                loot.add(found);
                haul = haul.plus(found.resources());
            }
            case Message.WorldSaved result -> saved = result.success();
            case Message.EnterArea area -> enter(area);
            case Message.TileChanged changed -> change(changed);
            case Message.Progress now -> update(now);
            case Message.NodesCompleted completed -> mapProgress.completeAll(completed.nodes());
            case Message.NodePinged pinged -> {
                if (worldMap == null || worldMap.node(pinged.node()) == null) {
                    throw new ProtocolException("Unbekannter Knoten: " + pinged.node());
                }
                pings.put(pinged.playerId(), new TimedPing(pinged.node(), ticks + PING_TICKS));
            }
            case Message.ReadyCheck check -> readyCheck = check;
            case Message.DungeonEnded ended -> lastResult = ended;
            case Message.Snapshot snapshot -> apply(snapshot);
            case Message.PlayerJoined joined -> players.put(joined.playerId(), joined);
            case Message.PlayerLeft left -> players.remove(left.playerId());
            case Message.Hit hit -> hits.add(hit);
            case Message.Disconnect disconnect -> fail(toFailure(disconnect.reason()));
        }
    }

    private void start(Message.Welcome welcome) throws ProtocolException {
        if (playerId != 0) {
            throw new ProtocolException("Doppelte Begrüßung");
        }
        playerId = welcome.playerId();
        worldSeed = welcome.worldSeed();
        worldMap = new WorldMap(worldSeed, data.worldMap());
        if (worldMap.checksum() != welcome.worldMapChecksum()) {
            fail(Failure.MAP_MISMATCH);
        }
    }

    private void update(Message.Progress now) {
        if (now.freeLevel() != mapProgress.freeLevel()) {
            MapProgress updated = new MapProgress(now.freeLevel());
            updated.completeAll(mapProgress.completed());
            mapProgress = updated;
        }
        progress = now;
    }

    /** Erzeugt die Karte des neuen Ortes und vergisst alles vom alten. */
    private void enter(Message.EnterArea area) throws ProtocolException {
        if (playerId == 0 || area.visit() <= visit) {
            throw new ProtocolException("Unerwarteter Ortswechsel");
        }
        requireKnown(area.state().weapon(), data.weapons());
        MapNode node = worldMap.node(area.node());
        if (node == null && area.node() != MapNode.BASE) {
            throw new ProtocolException("Unbekannter Knoten: " + area.node());
        }
        Dungeon generated = node == null ? null : DungeonGenerator.generate(worldSeed, node, data.dungeon());
        TileMap newMap = generated == null ? BaseMapGenerator.generate(worldSeed) : generated.map();
        if (newMap.checksum() != area.mapChecksum()) {
            fail(Failure.MAP_MISMATCH);
            return;
        }
        visit = area.visit();
        dungeon = generated;
        map = newMap;
        movement = new PlayerMovement(map, data);
        prediction = new Prediction(movement, area.state());
        // Die neue Vorhersage zählt ihre Eingaben wieder ab 1.
        inputClock = new SnapshotClock(0);
        shots = new Shots(data);
        snapshots.clear();
        others.clear();
        enemies.clear();
        hits.clear();
        loot.clear();
        haul = Resources.NONE;
        tileChanges.clear();
        pings.clear();
        status = Status.PLAYING;
    }

    private void change(Message.TileChanged changed) throws ProtocolException {
        if (map == null || !map.contains(changed.x(), changed.y())) {
            throw new ProtocolException("Tile außerhalb der Karte");
        }
        map.set(changed.x(), changed.y(), changed.type());
        tileChanges.add(changed);
    }

    private void apply(Message.Snapshot snapshot) throws ProtocolException {
        // UDP kann die Begrüßung oder einen Ortswechsel überholen und Updates vertauschen.
        if (status != Status.PLAYING || snapshot.visit() != visit || snapshot.tick() <= lastServerTick) {
            return;
        }
        WorldState base = snapshot.baseTick() == 0 ? WorldState.EMPTY : snapshots.get(snapshot.baseTick());
        if (base == null) {
            return;
        }
        WorldState world = snapshot.applyTo(base);
        requireKnownTypes(world);
        Map<Integer, PlayerState> states = world.players();
        lastServerTick = snapshot.tick();
        snapshots.put(snapshot.tick(), world);
        snapshots.headMap(snapshot.tick() - SNAPSHOT_HISTORY_TICKS).clear();
        clock.received(snapshot.tick(), ticks);
        if (snapshot.lastInputSequence() > 0) {
            inputClock.received(snapshot.tick(), snapshot.lastInputSequence());
        }
        others.keySet().retainAll(states.keySet());
        states.forEach((id, state) -> {
            if (id == playerId) {
                prediction.reconcile(state, snapshot.lastInputSequence());
            } else {
                others.computeIfAbsent(id, key -> new Interpolation<>()).add(snapshot.tick(), state);
            }
        });
        enemies.keySet().retainAll(world.enemies().keySet());
        world.enemies().forEach((id, state) ->
                enemies.computeIfAbsent(id, key -> new Interpolation<>()).add(snapshot.tick(), state));
        shots.update(world.projectiles(), self() == null ? SLOT_UNKNOWN : self().slot(),
                prediction.lastSequence() - 1, inputTick(0));
    }

    /** Nummern außerhalb der Spieldaten würden später beim Zeichnen zum Absturz führen. */
    private void requireKnownTypes(WorldState world) throws ProtocolException {
        for (PlayerState state : world.players().values()) {
            requireKnown(state.weapon(), data.weapons());
        }
        for (EnemyState state : world.enemies().values()) {
            requireKnown(state.type(), data.enemies());
        }
        for (ProjectileState state : world.projectiles().values()) {
            requireKnown(state.type(), data.projectiles());
        }
    }

    private static void requireKnown(int index, List<?> values) throws ProtocolException {
        if (index >= values.size()) {
            throw new ProtocolException("Unbekannte Nummer: " + index);
        }
    }

    private void fail(Failure reason) {
        status = Status.FAILED;
        failure = reason;
        connection.close();
    }

    private static Failure toFailure(DisconnectReason reason) {
        return switch (reason) {
            case WRONG_VERSION -> Failure.WRONG_VERSION;
            case INVALID_MESSAGE -> Failure.INVALID_MESSAGE;
            case SERVER_CLOSED -> Failure.SERVER_CLOSED;
            case SERVER_ERROR -> Failure.SERVER_ERROR;
            case SERVER_FULL -> Failure.SERVER_FULL;
            case WRONG_DATA -> Failure.WRONG_DATA;
            case TOO_MANY_MESSAGES -> Failure.TOO_MANY_MESSAGES;
            case LOGIN_TIMEOUT -> Failure.LOGIN_TIMEOUT;
            case ALREADY_ONLINE -> Failure.ALREADY_ONLINE;
            case WRONG_IDENTITY -> Failure.WRONG_IDENTITY;
            case SAVE_BROKEN -> Failure.SAVE_BROKEN;
        };
    }
}
