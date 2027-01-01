package terra.shared.net;

import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import terra.shared.base.BaseState;
import terra.shared.base.BuildingType;
import terra.shared.base.Resource;
import terra.shared.base.Resources;
import terra.shared.core.Angles;
import terra.shared.entity.Direction;
import terra.shared.entity.EnemyAction;
import terra.shared.entity.EnemyState;
import terra.shared.entity.InputButtons;
import terra.shared.entity.PlayerAction;
import terra.shared.entity.PlayerInput;
import terra.shared.entity.PlayerState;
import terra.shared.entity.ProjectileState;
import terra.shared.world.MapNode;
import terra.shared.world.TileType;
import terra.shared.world.WorldMap;

/** Eigenes Binärformat. Beim Lesen wird jeder Wert geprüft, überzählige Bytes gelten als Fehler. */
public final class MessageCodec {
    public static final int PROTOCOL_VERSION = 7;
    public static final int MAX_MESSAGE_BYTES = 1180;
    public static final int MAX_PLAYERS = 4;
    public static final int MAX_INPUTS = 60;
    /** So viele Gegner und Geschosse passen auch im ungünstigsten Fall zusammen in ein Zustandsupdate. */
    public static final int MAX_ENEMIES = 24;
    public static final int MAX_PROJECTILES = 16;
    /** So viele geschaffte Knoten passen höchstens in eine Nachricht. */
    public static final int MAX_COMPLETED_NODES = 250;
    private static final int MAX_NAME_BYTES = 64;

    private static final byte HELLO = 1;
    private static final byte INPUTS = 2;
    private static final byte START_DUNGEON = 3;
    private static final byte ANSWER = 4;
    private static final byte PING_NODE = 5;
    private static final byte LOGIN = 6;
    private static final byte UPGRADE = 7;
    private static final byte TRADE = 8;
    private static final byte BUY_POTION = 9;
    private static final byte DRINK_POTION = 10;
    private static final byte WELCOME = 64;
    private static final byte SNAPSHOT = 65;
    private static final byte DISCONNECT = 66;
    private static final byte PLAYER_JOINED = 67;
    private static final byte PLAYER_LEFT = 68;
    private static final byte HIT = 69;
    private static final byte ENTER_AREA = 70;
    private static final byte TILE_CHANGED = 71;
    private static final byte PROGRESS = 72;
    private static final byte READY_CHECK = 73;
    private static final byte DUNGEON_ENDED = 74;
    private static final byte NODES_COMPLETED = 75;
    private static final byte NODE_PINGED = 76;
    private static final byte CHALLENGE = 77;
    private static final byte BASE_STATUS = 78;
    private static final byte PURSE = 79;
    private static final byte LOOT = 80;
    private static final byte WORLD_SAVED = 81;
    /** Genauigkeit der Positionen von Gegnern und Geschossen: Achtelpixel. */
    private static final float POSITION_STEPS = 8;

    private MessageCodec() {
    }

    /** Liest ein Level aus einer Startoption. */
    public static int parseLevel(String value) {
        try {
            int level = Integer.parseInt(value);
            if (level >= 1 && level <= WorldMap.MAX_LEVEL) {
                return level;
            }
        } catch (NumberFormatException e) {
            // Die Meldung unten gilt für beides.
        }
        throw new IllegalArgumentException("Level muss eine Zahl von 1 bis " + WorldMap.MAX_LEVEL + " sein: " + value);
    }

    /** Rundet eine Position so, wie sie auch beim Empfänger ankommt. */
    public static float roundPosition(float value) {
        return Math.round(value * POSITION_STEPS) / POSITION_STEPS;
    }

    public static byte[] encode(Message message) {
        ByteBuffer out = ByteBuffer.allocate(MAX_MESSAGE_BYTES);
        switch (message) {
            case Message.Hello hello -> {
                out.put(HELLO).putInt(hello.protocolVersion()).putInt(hello.dataChecksum());
                writeName(out, hello.name());
                out.putLong(hello.playerKey().getMostSignificantBits())
                        .putLong(hello.playerKey().getLeastSignificantBits());
                writeBase64(out, hello.publicKey());
            }
            case Message.Login login -> writeBase64(out.put(LOGIN), login.signature());
            case Message.Upgrade upgrade -> out.put(UPGRADE).put((byte) upgrade.building().ordinal())
                    .put((byte) upgrade.level());
            case Message.Trade trade -> out.put(TRADE).put((byte) trade.resource().ordinal()).put(flag(trade.buy()));
            case Message.BuyPotion buy -> out.put(BUY_POTION);
            case Message.DrinkPotion drink -> out.put(DRINK_POTION);
            case Message.Challenge challenge -> writeBase64(out.put(CHALLENGE), challenge.nonce());
            case Message.BaseStatus status -> {
                out.put(BASE_STATUS);
                status.base().levels().forEach(level -> out.put(level.byteValue()));
                writeResources(out, status.base().stock());
            }
            case Message.Purse purse -> out.put(PURSE).putLong(purse.gold()).putInt(purse.potions());
            case Message.Loot loot -> writeResources(out.put(LOOT).putFloat(loot.x()).putFloat(loot.y())
                    .putLong(loot.gold()), loot.resources());
            case Message.WorldSaved saved -> out.put(WORLD_SAVED).put(flag(saved.success()));
            case Message.Inputs inputs -> {
                out.put(INPUTS).putInt(inputs.visit()).putInt(inputs.snapshotTick()).put((byte) inputs.inputs().size());
                out.putInt(inputs.inputs().isEmpty() ? 0 : inputs.inputs().getFirst().sequence());
                inputs.inputs().forEach(input -> writeKeys(out, input.keys()));
            }
            case Message.StartDungeon start -> out.put(START_DUNGEON).putInt(start.node());
            case Message.PingNode ping -> out.put(PING_NODE).putInt(ping.node());
            case Message.Answer answer -> out.put(ANSWER).put(flag(answer.ready()));
            case Message.Welcome welcome -> out.put(WELCOME).putInt(welcome.playerId()).putLong(welcome.worldSeed())
                    .putInt(welcome.worldMapChecksum());
            case Message.EnterArea area -> {
                out.put(ENTER_AREA).putInt(area.visit()).putInt(area.node()).putInt(area.mapChecksum());
                writeState(out, area.state());
            }
            case Message.TileChanged changed -> out.put(TILE_CHANGED).putShort((short) changed.x())
                    .putShort((short) changed.y()).put(changed.type().id());
            case Message.Progress progress ->
                    out.put(PROGRESS).putInt(progress.freeLevel()).putInt(progress.activeNode());
            case Message.NodesCompleted completed -> {
                out.put(NODES_COMPLETED).putShort((short) completed.nodes().size());
                completed.nodes().forEach(out::putInt);
            }
            case Message.NodePinged pinged -> out.put(NODE_PINGED).putInt(pinged.playerId()).putInt(pinged.node());
            case Message.ReadyCheck check -> out.put(READY_CHECK).putInt(check.node()).putInt(check.starterId())
                    .putInt(check.endTick()).put((byte) check.readySlots());
            case Message.DungeonEnded ended -> {
                out.put(DUNGEON_ENDED).put((byte) ended.result().ordinal())
                        .putInt(ended.node()).putInt(ended.seconds()).putInt(ended.kills())
                        .putInt(ended.chests()).putInt(ended.allChests()).putLong(ended.gold());
                writeResources(out, ended.found());
                writeResources(out, ended.stored());
                writeResources(out, ended.lost());
            }
            case Message.PlayerJoined joined -> {
                out.put(PLAYER_JOINED).putInt(joined.playerId()).put((byte) joined.slot());
                writeName(out, joined.name());
            }
            case Message.PlayerLeft left -> out.put(PLAYER_LEFT).putInt(left.playerId());
            case Message.Snapshot snapshot -> {
                out.put(SNAPSHOT).putInt(snapshot.visit()).putInt(snapshot.tick()).putInt(snapshot.baseTick())
                        .putInt(snapshot.lastInputSequence());
                writeDelta(out, snapshot.players(), MessageCodec::writeState);
                writeDelta(out, snapshot.enemies(), MessageCodec::writeEnemy);
                writeDelta(out, snapshot.projectiles(), MessageCodec::writeProjectile);
            }
            case Message.Hit hit -> {
                out.put(HIT).put(flag(hit.onEnemy())).putInt(hit.targetId()).putInt(hit.sourceId());
                out.putFloat(hit.x()).putFloat(hit.y());
                out.putFloat(hit.amount()).put(flag(hit.critical())).put(flag(hit.lethal()));
            }
            case Message.Disconnect disconnect -> out.put(DISCONNECT).put((byte) disconnect.reason().ordinal());
        }
        return Arrays.copyOf(out.array(), out.position());
    }

    /** Der Übertragungsweg hängt nur vom Nachrichtentyp ab. */
    public static Connection.Delivery deliveryOf(byte[] encoded) {
        return encoded[0] == INPUTS || encoded[0] == SNAPSHOT
                ? Connection.Delivery.UNRELIABLE : Connection.Delivery.RELIABLE;
    }

    /** Liest auf dem Server eine Nachricht eines Clients. */
    public static Message.FromClient decodeFromClient(byte[] bytes) throws ProtocolException {
        if (decode(bytes) instanceof Message.FromClient message) {
            return message;
        }
        throw new ProtocolException("Nachricht darf nur vom Server kommen");
    }

    /** Liest auf dem Client eine Nachricht des Servers. */
    public static Message.FromServer decodeFromServer(byte[] bytes) throws ProtocolException {
        if (decode(bytes) instanceof Message.FromServer message) {
            return message;
        }
        throw new ProtocolException("Nachricht darf nur vom Client kommen");
    }

    private static Message decode(byte[] bytes) throws ProtocolException {
        if (bytes.length == 0 || bytes.length > MAX_MESSAGE_BYTES) {
            throw new ProtocolException("Ungültige Länge: " + bytes.length);
        }
        ByteBuffer in = ByteBuffer.wrap(bytes);
        try {
            byte type = in.get();
            Message message = switch (type) {
                case HELLO -> readHello(in);
                case INPUTS -> readInputs(in);
                case START_DUNGEON -> new Message.StartDungeon(readNode(in));
                case PING_NODE -> new Message.PingNode(readNode(in));
                case ANSWER -> new Message.Answer(readFlag(in));
                case LOGIN -> new Message.Login(readBase64(in, LoginKey.SIGNATURE_BYTES));
                case UPGRADE -> new Message.Upgrade(readEnum(in, BuildingType.values()), readBuildingLevel(in, 1));
                case TRADE -> readTrade(in);
                case BUY_POTION -> new Message.BuyPotion();
                case DRINK_POTION -> new Message.DrinkPotion();
                case CHALLENGE -> new Message.Challenge(readBase64(in, LoginKey.NONCE_BYTES));
                case BASE_STATUS -> readBaseStatus(in);
                case PURSE -> new Message.Purse(readAmount(in), readCounter(in));
                case LOOT -> new Message.Loot(readFinite(in), readFinite(in), readAmount(in), readResources(in));
                case WORLD_SAVED -> new Message.WorldSaved(readFlag(in));
                case WELCOME -> new Message.Welcome(in.getInt(), in.getLong(), in.getInt());
                case ENTER_AREA -> new Message.EnterArea(readCounter(in), readNodeOrBase(in), in.getInt(),
                        readState(in));
                case TILE_CHANGED -> readTileChanged(in);
                case PROGRESS -> new Message.Progress(readLevel(in), readNodeOrBase(in));
                case NODES_COMPLETED -> readNodesCompleted(in);
                case NODE_PINGED -> new Message.NodePinged(in.getInt(), readNode(in));
                case READY_CHECK -> new Message.ReadyCheck(readNodeOrBase(in), in.getInt(), readCounter(in),
                        readCount(in, (1 << MAX_PLAYERS) - 1));
                case DUNGEON_ENDED -> new Message.DungeonEnded(readEnum(in, DungeonResult.values()), readNode(in),
                        readCounter(in), readCounter(in), readCounter(in), readCounter(in), readAmount(in),
                        readResources(in), readResources(in), readResources(in));
                case SNAPSHOT -> readSnapshot(in);
                case PLAYER_JOINED -> readPlayerJoined(in);
                case PLAYER_LEFT -> new Message.PlayerLeft(in.getInt());
                case HIT -> new Message.Hit(readFlag(in), in.getInt(), in.getInt(), readFinite(in),
                        readFinite(in), readNotNegative(in), readFlag(in), readFlag(in));
                case DISCONNECT -> new Message.Disconnect(readEnum(in, DisconnectReason.values()));
                default -> throw new ProtocolException("Unbekannter Nachrichtentyp: " + type);
            };
            if (in.hasRemaining()) {
                throw new ProtocolException("Überzählige Bytes: " + in.remaining());
            }
            return message;
        } catch (BufferUnderflowException e) {
            throw new ProtocolException("Nachricht ist zu kurz");
        }
    }

    /** Andere Versionen dürfen nach der Versionsnummer beliebige Felder haben, sie bekommen eine klare Absage. */
    private static Message.Hello readHello(ByteBuffer in) throws ProtocolException {
        int version = in.getInt();
        if (version != PROTOCOL_VERSION) {
            in.position(in.limit());
            return new Message.Hello(version, 0, "", new UUID(0, 0), "");
        }
        return new Message.Hello(version, in.getInt(), readName(in), new UUID(in.getLong(), in.getLong()),
                readBase64(in, LoginKey.PUBLIC_KEY_BYTES));
    }

    private static Message.Trade readTrade(ByteBuffer in) throws ProtocolException {
        Resource resource = readEnum(in, Resource.values());
        if (!resource.isTradable()) {
            throw new ProtocolException("Nicht handelbar: " + resource);
        }
        return new Message.Trade(resource, readFlag(in));
    }

    private static Message.BaseStatus readBaseStatus(ByteBuffer in) throws ProtocolException {
        List<Integer> levels = new ArrayList<>();
        for (int i = 0; i < BuildingType.values().length; i++) {
            levels.add(readBuildingLevel(in, 0));
        }
        return new Message.BaseStatus(new BaseState(levels, readResources(in)));
    }

    private static int readBuildingLevel(ByteBuffer in, int min) throws ProtocolException {
        int level = in.get();
        if (level < min || level > BuildingType.MAX_LEVEL) {
            throw new ProtocolException("Ungültige Ausbaustufe: " + level);
        }
        return level;
    }

    private static void writeResources(ByteBuffer out, Resources resources) {
        for (Resource resource : Resource.values()) {
            out.putLong(resources.get(resource));
        }
    }

    private static Resources readResources(ByteBuffer in) throws ProtocolException {
        Resources resources = Resources.NONE;
        for (Resource resource : Resource.values()) {
            resources = resources.with(resource, readAmount(in));
        }
        return resources;
    }

    private static long readAmount(ByteBuffer in) throws ProtocolException {
        long amount = in.getLong();
        if (amount < 0 || amount > Resources.MAX) {
            throw new ProtocolException("Ungültige Menge: " + amount);
        }
        return amount;
    }

    private static void writeBase64(ByteBuffer out, String text) {
        out.put(Base64.getDecoder().decode(text));
    }

    private static String readBase64(ByteBuffer in, int length) {
        byte[] bytes = new byte[length];
        in.get(bytes);
        return LoginKey.encode(bytes);
    }

    /** Ob die Stelle auf der Karte liegt, weiß erst der Empfänger. */
    private static Message.TileChanged readTileChanged(ByteBuffer in) throws ProtocolException {
        int x = in.getShort();
        int y = in.getShort();
        int type = in.get();
        if (x < 0 || y < 0 || !TileType.isKnown(type)) {
            throw new ProtocolException("Ungültiges Tile: " + type + " bei " + x + "," + y);
        }
        return new Message.TileChanged(x, y, TileType.byId(type));
    }

    private static int readLevel(ByteBuffer in) throws ProtocolException {
        int level = in.getInt();
        if (level < 1 || level > WorldMap.MAX_LEVEL) {
            throw new ProtocolException("Ungültiges Level: " + level);
        }
        return level;
    }

    /** Ob es den Knoten auf dieser Weltkarte gibt, weiß erst der Empfänger. */
    private static int readNode(ByteBuffer in) throws ProtocolException {
        int node = in.getInt();
        int level = MapNode.levelOf(node);
        if (level < 1 || level > WorldMap.MAX_LEVEL || MapNode.laneOf(node) >= MapNode.LANES) {
            throw new ProtocolException("Ungültiger Knoten: " + node);
        }
        return node;
    }

    private static int readNodeOrBase(ByteBuffer in) throws ProtocolException {
        in.mark();
        if (in.getInt() == MapNode.BASE) {
            return MapNode.BASE;
        }
        in.reset();
        return readNode(in);
    }

    private static Message.NodesCompleted readNodesCompleted(ByteBuffer in) throws ProtocolException {
        int count = in.getShort();
        if (count < 1 || count > MAX_COMPLETED_NODES) {
            throw new ProtocolException("Ungültige Anzahl: " + count);
        }
        List<Integer> nodes = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            nodes.add(readNode(in));
        }
        return new Message.NodesCompleted(nodes);
    }

    private static int readCounter(ByteBuffer in) throws ProtocolException {
        int value = in.getInt();
        if (value < 0) {
            throw new ProtocolException("Ungültige Zahl: " + value);
        }
        return value;
    }

    private static Message.Inputs readInputs(ByteBuffer in) throws ProtocolException {
        int visit = readCounter(in);
        int snapshotTick = in.getInt();
        int count = in.get();
        int first = in.getInt();
        if (snapshotTick < 0) {
            throw new ProtocolException("Ungültige Bestätigung: " + snapshotTick);
        }
        if (count < 1 || count > MAX_INPUTS) {
            throw new ProtocolException("Ungültige Zahl an Eingaben: " + count);
        }
        if (first <= 0 || first > Integer.MAX_VALUE - count) {
            throw new ProtocolException("Ungültige Eingabenummer: " + first);
        }
        List<Message.Input> inputs = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            inputs.add(new Message.Input(first + i, readKeys(in)));
        }
        return new Message.Inputs(visit, snapshotTick, inputs);
    }

    private static Message.PlayerJoined readPlayerJoined(ByteBuffer in) throws ProtocolException {
        int playerId = in.getInt();
        int slot = in.get();
        if (slot < 0 || slot >= MAX_PLAYERS) {
            throw new ProtocolException("Ungültiger Platz: " + slot);
        }
        return new Message.PlayerJoined(playerId, slot, readName(in));
    }

    private static Message.Snapshot readSnapshot(ByteBuffer in) throws ProtocolException {
        int visit = readCounter(in);
        int tick = in.getInt();
        int baseTick = in.getInt();
        int lastInputSequence = in.getInt();
        if (baseTick < 0 || baseTick >= tick) {
            throw new ProtocolException("Ungültiger Bezug: " + baseTick + " für Tick " + tick);
        }
        return new Message.Snapshot(visit, tick, baseTick, lastInputSequence,
                readDelta(in, MAX_PLAYERS, MessageCodec::readState),
                readDelta(in, MAX_ENEMIES, MessageCodec::readEnemy),
                readDelta(in, MAX_PROJECTILES, MessageCodec::readProjectile));
    }

    private interface Writer<T> {
        void write(ByteBuffer out, T value);
    }

    private interface Reader<T> {
        T read(ByteBuffer in) throws ProtocolException;
    }

    private static <T> void writeDelta(ByteBuffer out, Delta<T> delta, Writer<T> writer) {
        out.put((byte) delta.changed().size());
        delta.changed().forEach((id, value) -> writer.write(out.putInt(id), value));
        out.put((byte) delta.removed().size());
        delta.removed().forEach(out::putInt);
    }

    private static <T> Delta<T> readDelta(ByteBuffer in, int max, Reader<T> reader) throws ProtocolException {
        int changedCount = readCount(in, max);
        Map<Integer, T> changed = new TreeMap<>();
        for (int i = 0; i < changedCount; i++) {
            if (changed.put(in.getInt(), reader.read(in)) != null) {
                throw new ProtocolException("Doppelte Nummer");
            }
        }
        int removedCount = readCount(in, max);
        List<Integer> removed = new ArrayList<>(removedCount);
        for (int i = 0; i < removedCount; i++) {
            removed.add(in.getInt());
        }
        return new Delta<>(changed, removed);
    }

    private static int readCount(ByteBuffer in, int max) throws ProtocolException {
        int count = in.get();
        if (count < 0 || count > max) {
            throw new ProtocolException("Ungültige Anzahl: " + count);
        }
        return count;
    }

    private static void writeKeys(ByteBuffer out, PlayerInput keys) {
        out.putShort((short) keys.buttons()).putShort((short) keys.aim()).put((byte) keys.weapon())
                .putInt(keys.viewTick());
    }

    private static PlayerInput readKeys(ByteBuffer in) throws ProtocolException {
        int buttons = in.getShort();
        int aim = readAngle(in);
        int weapon = readIndex(in);
        int viewTick = in.getInt();
        if (!InputButtons.isValid(buttons)) {
            throw new ProtocolException("Ungültige Tasten: " + buttons);
        }
        if (viewTick < 0) {
            throw new ProtocolException("Ungültiger gesehener Tick: " + viewTick);
        }
        return new PlayerInput(buttons, aim, weapon, viewTick);
    }

    private static void writeName(ByteBuffer out, String name) {
        byte[] bytes = name.getBytes(StandardCharsets.UTF_8);
        out.put((byte) bytes.length).put(bytes);
    }

    private static String readName(ByteBuffer in) throws ProtocolException {
        int length = in.get();
        if (length < 1 || length > MAX_NAME_BYTES) {
            throw new ProtocolException("Ungültige Namenslänge: " + length);
        }
        byte[] bytes = new byte[length];
        in.get(bytes);
        // Ungültiges UTF-8 wird zu Ersatzzeichen, die im Namen nicht erlaubt sind.
        String name = new String(bytes, StandardCharsets.UTF_8);
        if (!PlayerNames.isValid(name)) {
            throw new ProtocolException("Ungültiger Name");
        }
        return name;
    }

    private static void writeState(ByteBuffer out, PlayerState state) {
        out.putFloat(state.x()).putFloat(state.y())
                .put((byte) state.facing().ordinal()).put(flag(state.moving()))
                .put((byte) state.action().ordinal()).putShort((short) state.actionTick())
                .putShort((short) state.aim()).put((byte) state.weapon())
                .putFloat(state.health()).putFloat(state.stamina()).putFloat(state.mana())
                .put((byte) state.revival());
    }

    private static PlayerState readState(ByteBuffer in) throws ProtocolException {
        PlayerState state = new PlayerState(readFinite(in), readFinite(in), readEnum(in, Direction.values()),
                readFlag(in), readEnum(in, PlayerAction.values()), in.getShort(), readAngle(in), readIndex(in),
                readNotNegative(in), readNotNegative(in), readNotNegative(in), in.get());
        if (state.actionTick() < 0) {
            throw new ProtocolException("Ungültige Dauer: " + state.actionTick());
        }
        requirePercent(state.revival());
        return state;
    }

    private static void writeEnemy(ByteBuffer out, EnemyState enemy) {
        out.put((byte) enemy.type());
        writePosition(out, enemy.x(), enemy.y());
        out.putShort((short) enemy.aim()).put((byte) enemy.action().ordinal()).putInt(enemy.actionStart())
                .put((byte) enemy.healthPercent());
    }

    private static EnemyState readEnemy(ByteBuffer in) throws ProtocolException {
        EnemyState enemy = new EnemyState(readIndex(in), readPosition(in), readPosition(in), readAngle(in),
                readEnum(in, EnemyAction.values()), in.getInt(), in.get());
        requirePercent(enemy.healthPercent());
        return enemy;
    }

    private static void writeProjectile(ByteBuffer out, ProjectileState projectile) {
        out.put((byte) projectile.type());
        writePosition(out, projectile.startX(), projectile.startY());
        out.putShort((short) projectile.aim()).putInt(projectile.spawnTick()).put((byte) projectile.owner())
                .putInt(projectile.sequence());
    }

    private static ProjectileState readProjectile(ByteBuffer in) throws ProtocolException {
        ProjectileState projectile = new ProjectileState(readIndex(in), readPosition(in), readPosition(in),
                readAngle(in), in.getInt(), in.get(), in.getInt());
        if (projectile.owner() < ProjectileState.ENEMY || projectile.owner() >= MAX_PLAYERS) {
            throw new ProtocolException("Ungültiger Schütze: " + projectile.owner());
        }
        return projectile;
    }

    private static void writePosition(ByteBuffer out, float x, float y) {
        out.putShort((short) Math.round(x * POSITION_STEPS)).putShort((short) Math.round(y * POSITION_STEPS));
    }

    private static float readPosition(ByteBuffer in) {
        return Short.toUnsignedInt(in.getShort()) / POSITION_STEPS;
    }

    private static int readAngle(ByteBuffer in) throws ProtocolException {
        int angle = in.getShort();
        if (!Angles.isValid(angle)) {
            throw new ProtocolException("Ungültiger Winkel: " + angle);
        }
        return angle;
    }

    /** Stelle in einer Liste der Spieldaten. Ob es sie gibt, weiß erst der Empfänger. */
    private static int readIndex(ByteBuffer in) throws ProtocolException {
        int index = in.get();
        if (index < 0) {
            throw new ProtocolException("Ungültige Nummer: " + index);
        }
        return index;
    }

    private static void requirePercent(int value) throws ProtocolException {
        if (value < 0 || value > 100) {
            throw new ProtocolException("Ungültiger Anteil: " + value);
        }
    }

    private static float readFinite(ByteBuffer in) throws ProtocolException {
        float value = in.getFloat();
        if (!Float.isFinite(value)) {
            throw new ProtocolException("Ungültige Zahl: " + value);
        }
        return value;
    }

    private static float readNotNegative(ByteBuffer in) throws ProtocolException {
        float value = readFinite(in);
        if (value < 0) {
            throw new ProtocolException("Ungültiger Wert: " + value);
        }
        return value;
    }

    private static byte flag(boolean value) {
        return (byte) (value ? 1 : 0);
    }

    private static boolean readFlag(ByteBuffer in) throws ProtocolException {
        byte value = in.get();
        if (value != 0 && value != 1) {
            throw new ProtocolException("Ungültiger Wahrheitswert: " + value);
        }
        return value == 1;
    }

    private static <E> E readEnum(ByteBuffer in, E[] values) throws ProtocolException {
        int index = in.get();
        if (index < 0 || index >= values.length) {
            throw new ProtocolException("Ungültiger Aufzählungswert: " + index);
        }
        return values[index];
    }
}
