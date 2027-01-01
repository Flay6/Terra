package terra.server.core;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Queue;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;

import terra.server.base.HomeBase;
import terra.server.dungeon.DungeonRun;
import terra.server.entity.ServerPlayer;
import terra.server.net.ClientSession;
import terra.server.net.Interest;
import terra.server.save.CharacterSave;
import terra.server.save.SaveException;
import terra.server.save.UnsavedWorld;
import terra.server.save.WorldSave;
import terra.server.save.WorldStorage;
import terra.shared.base.BaseState;
import terra.shared.base.BuildingType;
import terra.shared.base.Resources;
import terra.shared.combat.Balancing;
import terra.shared.core.GameConstants;
import terra.shared.data.GameData;
import terra.shared.dungeon.Usable;
import terra.shared.entity.PlayerState;
import terra.shared.entity.Spectating;
import terra.shared.net.Connection;
import terra.shared.net.DisconnectReason;
import terra.shared.net.DungeonResult;
import terra.shared.net.LoginKey;
import terra.shared.net.Message;
import terra.shared.net.MessageCodec;
import terra.shared.net.PlayerNames;
import terra.shared.net.ProtocolException;
import terra.shared.net.WorldState;
import terra.shared.world.MapNode;
import terra.shared.world.MapProgress;
import terra.shared.world.Pathfinder.Tile;
import terra.shared.world.WorldMap;

/**
 * Maßgebliche Simulation. Außer {@link #accept} darf nur ein einziger Thread die Methoden aufrufen.
 */
public final class GameServer {
    /** So viele Nachrichten eines Clients werden je Tick höchstens gelesen, der Rest wartet. */
    private static final int MAX_MESSAGES_PER_TICK = 64;
    static final int LOGIN_TIMEOUT_TICKS = 5 * GameConstants.TICKS_PER_SECOND;
    /** Pause nach einer Bereit-Abfrage, damit niemand die anderen damit überhäuft. */
    private static final int VOTE_PAUSE_TICKS = GameConstants.TICKS_PER_SECOND;
    /**
     * So lange gilt der Wunsch nach einem Dungeon. Er kommt über TCP und überholt damit die letzten Schritte zum
     * Portal, die der Server noch nicht verrechnet hat.
     */
    private static final int REQUEST_TICKS = GameConstants.TICKS_PER_SECOND / 2;
    /** Pause zwischen zwei Markierungen eines Spielers auf der Weltkarte. */
    private static final int PING_PAUSE_TICKS = GameConstants.TICKS_PER_SECOND / 2;

    /** Änderungen werden gesammelt und höchstens so oft gespeichert. */
    private static final int SAVE_PAUSE_TICKS = 5 * GameConstants.TICKS_PER_SECOND;
    /** Spielraum für Schritte, die der Server noch nicht verrechnet hat. */
    private static final double BUILDING_RANGE = BuildingType.USE_RANGE + 24;
    private static final Logger LOG = System.getLogger(GameServer.class.getName());

    private final long worldSeed;
    private final SecureRandom secureRandom = new SecureRandom();
    private final Balancing balancing;
    private final WorldStorage storage;
    private final HomeBase home;
    private BaseState sentBase;
    /** Alle Charaktere, die seit dem Start hier waren. Die Datei kann dagegen veraltet sein. */
    private final Map<UUID, CharacterSave> characters = new HashMap<>();
    /** Seit dem letzten Speichern geändert. */
    private final Set<UUID> changedCharacters = new HashSet<>();
    private boolean changed;
    private int nextSaveTick;
    private final int dataChecksum;
    private final GameData data;
    private final Area base;
    /** {@code null}, solange niemand unterwegs ist. */
    private Area dungeon;
    /** {@code null}, solange keine Bereit-Abfrage läuft. */
    private ReadyVote vote;
    private Message.ReadyCheck sentVote = Message.ReadyCheck.NONE;
    private int nextVoteTick;
    private final WorldMap worldMap;
    private final int worldMapChecksum;
    /** Gehört der Welt, also allen Spielern gemeinsam. */
    private final MapProgress progress;
    private final Queue<Connection> newConnections = new ConcurrentLinkedQueue<>();
    private final List<ClientSession> sessions = new ArrayList<>();
    /** Wer gerade im Dungeon ist. Alle anderen sind in der Basis. */
    private final Set<ClientSession> travellers = new HashSet<>();
    private int tick;
    private int nextPlayerId = 1;

    public GameServer(long worldSeed, GameData data) {
        this(worldSeed, data, 1);
    }

    /** @param freeLevel bis zu diesem Level sind alle Knoten der Weltkarte von Anfang an offen */
    public GameServer(long worldSeed, GameData data, int freeLevel) {
        this(data, newWorld(worldSeed, data, freeLevel), new UnsavedWorld());
    }

    /** Setzt eine gespeicherte Welt fort. {@link #stop} schließt auch die Ablage. */
    public GameServer(GameData data, WorldSave world, WorldStorage storage) {
        this.worldSeed = world.seed();
        this.storage = storage;
        this.balancing = new Balancing(data);
        this.home = new HomeBase(world.base(), data);
        this.sentBase = world.base();
        this.tick = world.clock() % data.world().dayTicks();
        this.dataChecksum = data.checksum();
        this.data = data;
        this.base = Area.base(worldSeed, data);
        this.worldMap = new WorldMap(worldSeed, data.worldMap());
        this.worldMapChecksum = worldMap.checksum();
        this.progress = new MapProgress(world.freeLevel());
        progress.completeAll(world.completed());
    }

    /** Anfang einer neuen Welt. */
    public static WorldSave newWorld(long seed, GameData data, int freeLevel) {
        return new WorldSave(seed, freeLevel, List.of(), new Balancing(data).newBase(), 0);
    }

    /** Meldet eine neue Verbindung an. Aus jedem Thread aufrufbar. */
    public void accept(Connection connection) {
        newConnections.add(connection);
    }

    public void tick() {
        tick++;
        acceptWaiting();
        for (ClientSession session : sessions) {
            readMessages(session);
        }
        removeClosed();
        base.tick(tick, playersIn(base));
        checkRequests();
        sendHits(base);
        if (dungeon != null) {
            dungeon.tick(tick, playersIn(dungeon));
            sendHits(dungeon);
            sendTileChanges();
            sendDrops();
            checkDungeon();
        }
        checkVote();
        sendPossessions();
        saveIfDue();
        if (tick % GameConstants.SNAPSHOT_INTERVAL_TICKS == 0) {
            sendSnapshots();
        }
    }

    /** Beendet die Welt: erst speichern, dann alle trennen. Nach einem Fehler gilt der letzte gute Stand. */
    public void stop(DisconnectReason reason) {
        if (reason != DisconnectReason.SERVER_ERROR) {
            if (dungeon != null) {
                storeHaul(DungeonResult.DEFEATED);
                dungeon = null;
                travellers.clear();
            }
            sessions.forEach(this::rememberCharacter);
            save();
        }
        disconnectAll(reason);
        storage.close();
    }

    private void disconnectAll(DisconnectReason reason) {
        acceptWaiting();
        for (Iterator<ClientSession> iterator = sessions.iterator(); iterator.hasNext(); ) {
            iterator.next().disconnect(reason);
            iterator.remove();
        }
    }

    private void acceptWaiting() {
        Connection connection;
        while ((connection = newConnections.poll()) != null) {
            sessions.add(new ClientSession(connection, tick));
        }
    }

    private void removeClosed() {
        List<Integer> left = new ArrayList<>();
        sessions.removeIf(session -> {
            if (session.connection().isOpen()) {
                return false;
            }
            if (session.player() != null) {
                left.add(session.player().id());
                rememberCharacter(session);
            }
            travellers.remove(session);
            return true;
        });
        if (!left.isEmpty()) {
            save();
        }
        left.forEach(id -> broadcast(new Message.PlayerLeft(id)));
    }

    private List<ClientSession> sessionsIn(Area area) {
        return sessions.stream().filter(session -> session.player() != null && areaOf(session) == area).toList();
    }

    private List<ServerPlayer> playersIn(Area area) {
        return sessionsIn(area).stream().map(ClientSession::player).toList();
    }

    private Area areaOf(ClientSession session) {
        return travellers.contains(session) ? dungeon : base;
    }

    /** Beendet den Dungeon bei Niederlage oder wenn alle Spieler getrennt sind. */
    private void checkDungeon() {
        int leaving = dungeon.run().takeLeavingPlayer();
        if (leaving != 0) {
            startVote(0, leaving);
        }
        if (playersIn(dungeon).isEmpty()) {
            // Sonst wäre Beenden der beste Ausweg kurz vor der Niederlage.
            storeHaul(DungeonResult.DEFEATED);
            closeDungeon();
        } else if (dungeon.battle().isDefeated()) {
            endDungeon(DungeonResult.DEFEATED);
        }
    }

    private void checkRequests() {
        for (ClientSession session : sessionsIn(base)) {
            int node = session.requestedNode(tick);
            if (node != MapNode.BASE) {
                requestDungeon(session, node);
            }
        }
    }

    private void requestDungeon(ClientSession session, int node) {
        PlayerState state = session.player().state();
        Tile portal = Usable.near(base.map(), state.x(), state.y());
        // Ein ehrlicher Client kann hier landen, wenn jemand anders schneller war. Das ist kein Regelverstoß.
        if (dungeon == null && isOpen(node) && !state.isOut() && portal != null) {
            session.forgetRequest();
            startVote(node, session.player().id());
        }
    }

    /** Gibt es den Knoten und ist er freigeschaltet? */
    private boolean isOpen(int id) {
        MapNode node = worldMap.node(id);
        return node != null && progress.status(worldMap, node) != MapProgress.Status.LOCKED;
    }

    private void startVote(int node, int playerId) {
        if (vote == null && tick >= nextVoteTick) {
            vote = new ReadyVote(node, playerId, tick + GameConstants.ticks(data.dungeon().readySeconds()));
        }
    }

    private void answerVote(ClientSession session, boolean ready) {
        if (vote == null || areaOf(session) != voteArea()) {
            return;
        }
        if (ready) {
            vote.accept(session.player().id());
        } else {
            endVote();
        }
    }

    /** Aufgebrochen wird in der Basis, zurückgekehrt aus dem Dungeon. */
    private Area voteArea() {
        return vote.node() == MapNode.BASE ? dungeon : base;
    }

    private void endVote() {
        vote = null;
        nextVoteTick = tick + VOTE_PAUSE_TICKS;
    }

    private void checkVote() {
        if (vote != null) {
            List<ServerPlayer> voters = playersIn(voteArea());
            if (vote.isUnanimous(voters)) {
                int node = vote.node();
                endVote();
                if (node == MapNode.BASE) {
                    endDungeon(dungeon.run().isCompleted() ? DungeonResult.COMPLETED : DungeonResult.ABANDONED);
                } else {
                    startDungeon(worldMap.node(node));
                }
            } else if (voters.isEmpty() || vote.isExpired(tick)) {
                endVote();
            }
        }
        Message.ReadyCheck current = vote == null ? Message.ReadyCheck.NONE : vote.message(playersIn(voteArea()));
        if (!current.equals(sentVote)) {
            sentVote = current;
            broadcast(current);
        }
    }

    private void startDungeon(MapNode node) {
        List<ClientSession> group = sessionsIn(base);
        dungeon = Area.dungeon(worldSeed, node, data, group.size(),
                home.state().level(BuildingType.PORTAL), tick);
        travellers.addAll(group);
        group.forEach(session -> enter(session, dungeon));
        broadcast(progress());
    }

    private void endDungeon(DungeonResult result) {
        DungeonRun run = dungeon.run();
        if (result == DungeonResult.COMPLETED && progress.complete(dungeon.node())) {
            broadcast(new Message.NodesCompleted(List.of(dungeon.node())));
        }
        Stored haul = storeHaul(result);
        for (ClientSession session : sessionsIn(dungeon)) {
            travellers.remove(session);
            enter(session, base);
            session.send(new Message.DungeonEnded(result, dungeon.node(), run.seconds(tick), dungeon.battle().kills(),
                    run.chestsOpenedBy(session.player().id()), run.chestCount(),
                    run.goldOf(session.player().id()), run.haul(), haul.stored(), haul.lost()));
        }
        closeDungeon();
        save();
    }

    private record Stored(Resources stored, Resources lost) {
    }

    /** Bringt die gesammelten Rohstoffe ins Lager, nach einer Niederlage nur einen Teil. */
    private Stored storeHaul(DungeonResult result) {
        Resources haul = dungeon.run().haul();
        Resources lost = result == DungeonResult.DEFEATED ? balancing.lostOnDefeat(haul) : Resources.NONE;
        return new Stored(home.store(haul.minus(lost)), lost);
    }

    private void closeDungeon() {
        if (vote != null && vote.node() == MapNode.BASE) {
            endVote();
        }
        dungeon = null;
        travellers.clear();
        broadcast(progress());
    }

    private void enter(ClientSession session, Area area) {
        ServerPlayer player = session.player();
        session.enter(area.node(), area.startChecksum(),
                area.spawn(player.slot(), player.state().weapon(), player.stats(), data));
    }

    private Message.Progress progress() {
        return new Message.Progress(progress.freeLevel(), dungeon == null ? MapNode.BASE : dungeon.node());
    }

    private void readMessages(ClientSession session) {
        if (session.player() == null && tick - session.connectedTick() > LOGIN_TIMEOUT_TICKS) {
            session.disconnect(DisconnectReason.LOGIN_TIMEOUT);
            return;
        }
        session.refillMessageBudget();
        try {
            for (int i = 0; i < MAX_MESSAGES_PER_TICK && session.connection().isOpen(); i++) {
                byte[] bytes = session.connection().poll();
                if (bytes == null) {
                    return;
                }
                if (!session.spendMessage()) {
                    session.disconnect(DisconnectReason.TOO_MANY_MESSAGES);
                    return;
                }
                handle(session, MessageCodec.decodeFromClient(bytes));
            }
        } catch (ProtocolException e) {
            session.disconnect(DisconnectReason.INVALID_MESSAGE);
        }
    }

    private void handle(ClientSession session, Message.FromClient message) throws ProtocolException {
        switch (message) {
            case Message.Hello hello -> {
                if (session.hello() != null) {
                    throw new ProtocolException("Doppelte Anmeldung");
                }
                greet(session, hello);
            }
            case Message.Login login -> {
                if (session.hello() == null || session.player() != null) {
                    throw new ProtocolException("Unerwarteter Nachweis");
                }
                logIn(session, login);
            }
            case Message.Inputs inputs -> {
                requireJoined(session);
                // Nach einem Ortswechsel treffen noch kurz Eingaben vom alten Ort ein.
                if (inputs.visit() == session.visit()) {
                    session.confirmSnapshot(inputs.snapshotTick());
                    inputs.inputs().forEach(session.player()::receive);
                }
            }
            case Message.StartDungeon start -> {
                requireJoined(session);
                if (areaOf(session) == base) {
                    session.request(start.node(), tick + REQUEST_TICKS);
                }
            }
            case Message.PingNode ping -> {
                requireJoined(session);
                if (areaOf(session) == base && worldMap.node(ping.node()) != null
                        && session.mayPing(tick, PING_PAUSE_TICKS)) {
                    Message.NodePinged pinged = new Message.NodePinged(session.player().id(), ping.node());
                    sessionsIn(base).forEach(present -> present.send(pinged));
                }
            }
            case Message.Answer answer -> {
                requireJoined(session);
                answerVote(session, answer.ready());
            }
            case Message.Upgrade upgrade -> {
                requireJoined(session);
                if (isAt(session, upgrade.building())) {
                    home.upgrade(session.player(), upgrade.building(), upgrade.level());
                    applyStats();
                }
            }
            case Message.Trade trade -> {
                requireJoined(session);
                if (isAt(session, BuildingType.TRADER)) {
                    if (trade.buy()) {
                        home.buy(session.player(), trade.resource());
                    } else {
                        home.sell(session.player(), trade.resource(), allPlayers());
                    }
                }
            }
            case Message.BuyPotion buy -> {
                requireJoined(session);
                if (isAt(session, BuildingType.ALCHEMIST)) {
                    home.buyPotion(session.player());
                }
            }
            case Message.DrinkPotion drink -> {
                requireJoined(session);
                home.drinkPotion(session.player(), tick);
            }
        }
    }

    private static void requireJoined(ClientSession session) throws ProtocolException {
        if (session.player() == null) {
            throw new ProtocolException("Nachricht vor der Anmeldung");
        }
    }

    /** Steht der Spieler in der Basis vor diesem Gebäude? */
    private boolean isAt(ClientSession session, BuildingType type) {
        PlayerState state = session.player().state();
        return areaOf(session) == base && !state.isOut()
                && type.distance(base.map(), state.x(), state.y()) <= BUILDING_RANGE;
    }

    private List<ServerPlayer> allPlayers() {
        return sessions.stream().map(ClientSession::player).filter(Objects::nonNull).toList();
    }

    /** Der Ausbau wirkt sofort auch für alle, die gerade im Dungeon sind. */
    private void applyStats() {
        allPlayers().forEach(player -> player.setStats(home.stats()));
    }

    /** Sendet Basis und Besitz, sobald sich etwas geändert hat. */
    private void sendPossessions() {
        if (!home.state().equals(sentBase)) {
            sentBase = home.state();
            changed = true;
            broadcast(new Message.BaseStatus(sentBase));
        }
        for (ClientSession session : sessions) {
            changed |= session.player() != null && session.updatePurse();
        }
    }

    private void saveIfDue() {
        if (changed && tick >= nextSaveTick) {
            sessions.forEach(this::rememberCharacter);
            save();
        }
        Boolean success = storage.pollResult();
        if (success != null) {
            broadcast(new Message.WorldSaved(success));
        }
    }

    private void save() {
        changed = false;
        nextSaveTick = tick + SAVE_PAUSE_TICKS;
        storage.save(new WorldSave(worldSeed, progress.freeLevel(), progress.completed(), home.state(),
                tick % data.world().dayTicks()), changedCharacters.stream().map(characters::get).toList());
        changedCharacters.clear();
    }

    /** Übernimmt den Stand eines Spielers für das nächste Speichern. */
    private void rememberCharacter(ClientSession session) {
        ServerPlayer player = session.player();
        if (player == null) {
            return;
        }
        Message.Hello hello = session.hello();
        CharacterSave now = new CharacterSave(hello.playerKey(), hello.publicKey(), hello.name(),
                data.weapons().get(player.state().weapon()).id(), player.gold(), player.potions());
        // Wer nur kurz hereinschaut, hinterlässt keine Datei.
        boolean untouched = now.gold() == 0 && now.potions() == 0 && player.state().weapon() == 0;
        if (untouched && !characters.containsKey(now.id())) {
            return;
        }
        if (!now.equals(characters.put(now.id(), now))) {
            changedCharacters.add(now.id());
        }
    }

    /** Gespeicherter Charakter oder {@code null}, wenn der Spieler hier neu ist. */
    private CharacterSave characterOf(UUID id) throws SaveException {
        CharacterSave known = characters.get(id);
        if (known == null) {
            known = storage.loadCharacter(id);
            if (known != null) {
                characters.put(id, known);
            }
        }
        return known;
    }

    private int weaponIndex(String id) {
        for (int i = 0; i < data.weapons().size(); i++) {
            if (data.weapons().get(i).id().equals(id)) {
                return i;
            }
        }
        // Eine Waffe, die es nicht mehr gibt, ist kein Grund, den Charakter abzulehnen.
        return 0;
    }

    private void greet(ClientSession session, Message.Hello hello) {
        if (hello.protocolVersion() != MessageCodec.PROTOCOL_VERSION) {
            session.disconnect(DisconnectReason.WRONG_VERSION);
            return;
        }
        if (hello.dataChecksum() != dataChecksum) {
            session.disconnect(DisconnectReason.WRONG_DATA);
            return;
        }
        byte[] nonce = new byte[LoginKey.NONCE_BYTES];
        secureRandom.nextBytes(nonce);
        session.challenge(hello, LoginKey.encode(nonce));
    }

    private void logIn(ClientSession session, Message.Login login) {
        Message.Hello hello = session.hello();
        CharacterSave character;
        try {
            character = characterOf(hello.playerKey());
        } catch (SaveException e) {
            LOG.log(Level.ERROR, "Charakter nicht lesbar", e);
            session.disconnect(DisconnectReason.SAVE_BROKEN);
            return;
        }
        if (!session.isSignedCorrectly(login.signature())
                || character != null && !character.publicKey().equals(hello.publicKey())) {
            session.disconnect(DisconnectReason.WRONG_IDENTITY);
            return;
        }
        for (ClientSession other : sessions) {
            if (other.player() != null && other.connection().isOpen()
                    && other.playerKey().equals(hello.playerKey())) {
                session.disconnect(other.hello().publicKey().equals(hello.publicKey())
                        ? DisconnectReason.ALREADY_ONLINE : DisconnectReason.WRONG_IDENTITY);
                return;
            }
        }
        join(session, hello, character);
    }

    private void join(ClientSession session, Message.Hello hello, CharacterSave character) {
        Set<Integer> slots = new HashSet<>();
        Set<String> names = new HashSet<>();
        for (ClientSession other : sessions) {
            // Gerade getrennte Spieler geben Platz und Name sofort frei.
            if (other.player() != null && other.connection().isOpen()) {
                slots.add(other.player().slot());
                names.add(other.player().name());
            }
        }
        if (slots.size() >= MessageCodec.MAX_PLAYERS) {
            session.disconnect(DisconnectReason.SERVER_FULL);
            return;
        }
        int slot = 0;
        while (slots.contains(slot)) {
            slot++;
        }
        ServerPlayer player = new ServerPlayer(nextPlayerId++, slot, PlayerNames.unique(hello.name(), names),
                base.spawn(slot, character == null ? 0 : weaponIndex(character.weapon()), home.stats(), data),
                home.stats());
        if (character != null) {
            player.restore(character.gold(), character.potions());
        }
        session.send(new Message.Welcome(player.id(), worldSeed, worldMapChecksum));
        for (ClientSession other : sessions) {
            if (other.player() != null) {
                session.send(joined(other.player()));
            }
        }
        session.join(player);
        broadcast(joined(player));
        session.send(progress());
        sendCompleted(session);
        session.send(sentVote);
        session.send(new Message.BaseStatus(sentBase));
        session.updatePurse();
        // Läuft gerade ein Dungeon, wartet der Neue hier auf die anderen.
        enter(session, base);
    }

    private void sendCompleted(ClientSession session) {
        List<Integer> nodes = progress.completed();
        for (int from = 0; from < nodes.size(); from += MessageCodec.MAX_COMPLETED_NODES) {
            session.send(new Message.NodesCompleted(
                    nodes.subList(from, Math.min(nodes.size(), from + MessageCodec.MAX_COMPLETED_NODES))));
        }
    }

    private static Message.PlayerJoined joined(ServerPlayer player) {
        return new Message.PlayerJoined(player.id(), player.slot(), player.name());
    }

    private void broadcast(Message.FromServer message) {
        for (ClientSession session : sessions) {
            if (session.player() != null) {
                session.send(message);
            }
        }
    }

    private void sendSnapshots() {
        sendSnapshots(base);
        if (dungeon != null) {
            sendSnapshots(dungeon);
        }
    }

    private void sendSnapshots(Area area) {
        List<ClientSession> present = sessionsIn(area);
        Map<Integer, PlayerState> players = states(present);
        for (ClientSession session : present) {
            PlayerState viewer = viewOf(session, players);
            Interest interest = new Interest(viewer, area.map());
            session.sendSnapshot(tick, new WorldState(players, area.battle().visibleEnemies(viewer, interest),
                    area.battle().visibleProjectiles(viewer, interest)));
        }
    }

    private static Map<Integer, PlayerState> states(List<ClientSession> present) {
        Map<Integer, PlayerState> players = new TreeMap<>();
        present.forEach(session -> players.put(session.player().id(), session.player().state()));
        return players;
    }

    /** Ausgeschiedene sehen, was der beobachtete Mitspieler sieht. */
    private static PlayerState viewOf(ClientSession session, Map<Integer, PlayerState> players) {
        PlayerState own = session.player().state();
        return own.isDead() ? players.getOrDefault(Spectating.target(players), own) : own;
    }

    /** Treffer erfährt nur, wer sie sehen kann. */
    private void sendHits(Area area) {
        List<Message.Hit> hits = area.battle().drainHits();
        if (hits.isEmpty()) {
            return;
        }
        List<ClientSession> present = sessionsIn(area);
        Map<Integer, PlayerState> players = states(present);
        for (ClientSession session : present) {
            Interest interest = new Interest(viewOf(session, players), area.map());
            hits.stream().filter(hit -> interest.contains(hit.x(), hit.y())).forEach(session::send);
        }
    }

    private void sendDrops() {
        for (DungeonRun.Drop drop : dungeon.run().drainDrops()) {
            sessionsIn(dungeon).stream().filter(session -> drop.playerIds().contains(session.player().id()))
                    .forEach(session -> session.send(drop.message()));
        }
    }

    private void sendTileChanges() {
        for (DungeonRun.Change change : dungeon.run().drainChanges()) {
            for (ClientSession session : sessionsIn(dungeon)) {
                if (change.playerId() == 0 || change.playerId() == session.player().id()) {
                    session.send(change.tile());
                }
            }
        }
    }
}
