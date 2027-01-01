package terra.shared.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.security.KeyPair;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import terra.shared.base.BaseState;
import terra.shared.base.BuildingType;
import terra.shared.base.Resource;
import terra.shared.base.Resources;
import terra.shared.core.SplitMix64;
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

class MessageCodecTest {
    private static final int NODE = MapNode.idOf(1, 0);
    private static final int LAST_NODE = MapNode.idOf(WorldMap.MAX_LEVEL, MapNode.LANES - 1);
    private static final PlayerState STATE = new PlayerState(12.5f, -3.25f, Direction.LEFT, true,
            PlayerAction.SPECIAL, 17, 4095, 2, 88.5f, 12.25f, 60, 0);
    private static final EnemyState ENEMY = new EnemyState(1, 1500.125f, 0, 2048, EnemyAction.WINDUP, 123_456, 100);
    private static final ProjectileState SHOT = new ProjectileState(3, 8.5f, 1023.875f, 1, 99, 3, 4711);
    private static final UUID PLAYER = new UUID(-5, 77);
    private static final String PUBLIC_KEY = LoginKey.encode(new byte[LoginKey.PUBLIC_KEY_BYTES]);
    private static final Resources RESOURCES = new Resources(1, Resources.MAX, 0, 12);
    private static final List<Message.FromClient> FROM_CLIENT =
            List.of(new Message.Hello(MessageCodec.PROTOCOL_VERSION, -9, "Jörg 2", PLAYER, PUBLIC_KEY),
                    new Message.Login(LoginKey.encode(new byte[LoginKey.SIGNATURE_BYTES])),
                    new Message.Upgrade(BuildingType.TRADER, BuildingType.MAX_LEVEL),
                    new Message.Trade(Resource.ORE, true),
                    new Message.BuyPotion(),
                    new Message.DrinkPotion(),
                    new Message.StartDungeon(NODE),
                    new Message.StartDungeon(LAST_NODE),
                    new Message.PingNode(LAST_NODE),
                    new Message.Answer(true),
                    new Message.Answer(false),
                    new Message.Inputs(0, 0, List.of(new Message.Input(1, PlayerInput.keys(InputButtons.ALL)))),
                    new Message.Inputs(3, 77, IntStream.range(0, MessageCodec.MAX_INPUTS)
                            .mapToObj(i -> new Message.Input(1000 + i,
                                    new PlayerInput(i % 256, i * 69, i % 3, 5000 + i))).toList()));
    private static final List<Message.FromServer> FROM_SERVER = List.of(
            new Message.Challenge(LoginKey.encode(new byte[LoginKey.NONCE_BYTES])),
            new Message.BaseStatus(new BaseState(List.of(1, 0, 10, 4, 5, 6), RESOURCES)),
            new Message.Purse(Resources.MAX, 5),
            new Message.Loot(8.5f, 99, 7, RESOURCES),
            new Message.WorldSaved(false),
            new Message.Welcome(3, Long.MIN_VALUE, -7),
            new Message.EnterArea(1, 0, -5, STATE),
            new Message.EnterArea(8, 10_000, 5, STATE),
            new Message.TileChanged(0, 300, TileType.PORTAL),
            new Message.Progress(7, 0),
            new Message.Progress(WorldMap.MAX_LEVEL, LAST_NODE),
            new Message.NodesCompleted(List.of(NODE)),
            new Message.NodesCompleted(Collections.nCopies(MessageCodec.MAX_COMPLETED_NODES, LAST_NODE)),
            new Message.NodePinged(2, NODE),
            Message.ReadyCheck.NONE,
            new Message.ReadyCheck(MapNode.idOf(4, 6), 2, 99_999, 0b1010),
            new Message.DungeonEnded(DungeonResult.ABANDONED, MapNode.idOf(3, 2), 75, 12, 1, 2, 99,
                    RESOURCES, Resources.NONE, RESOURCES),
            new Message.PlayerJoined(5, 3, "Spieler-2"),
            new Message.PlayerLeft(5),
            new Message.Snapshot(1, 9, 0, 8, Delta.none(), Delta.none(), Delta.none()),
            new Message.Snapshot(2, 9, 7, 8, new Delta<>(Map.of(1, STATE, 2, STATE), List.of(3, 4)),
                    new Delta<>(Map.of(7, ENEMY), List.of(8)), new Delta<>(Map.of(9, SHOT), List.of())),
            new Message.Hit(true, 12, 1, 100.5f, 20, 33.3f, true, false),
            new Message.Hit(false, 1, 0, 0, 0, 0, false, true),
            new Message.Disconnect(DisconnectReason.SERVER_ERROR));

    @Test
    void roundTrip() throws ProtocolException {
        for (Message.FromClient message : FROM_CLIENT) {
            assertEquals(message, MessageCodec.decodeFromClient(MessageCodec.encode(message)));
        }
        for (Message.FromServer message : FROM_SERVER) {
            assertEquals(message, MessageCodec.decodeFromServer(MessageCodec.encode(message)));
        }
    }

    @Test
    void rejectsTruncatedAndExtendedMessages() {
        for (Message.FromClient message : FROM_CLIENT) {
            byte[] bytes = MessageCodec.encode(message);
            for (int length = 0; length < bytes.length; length++) {
                rejectFromClient(Arrays.copyOf(bytes, length));
            }
            rejectFromClient(Arrays.copyOf(bytes, bytes.length + 1));
        }
        for (Message.FromServer message : FROM_SERVER) {
            byte[] bytes = MessageCodec.encode(message);
            for (int length = 0; length < bytes.length; length++) {
                rejectFromServer(Arrays.copyOf(bytes, length));
            }
            rejectFromServer(Arrays.copyOf(bytes, bytes.length + 1));
        }
    }

    @Test
    void rejectsWrongDirection() {
        FROM_SERVER.forEach(message -> rejectFromClient(MessageCodec.encode(message)));
        FROM_CLIENT.forEach(message -> rejectFromServer(MessageCodec.encode(message)));
    }

    @Test
    void rejectsInvalidInputValues() {
        rejectFromClient(inputs(0, new Message.Input(0, PlayerInput.keys(0))));
        rejectFromClient(inputs(0, new Message.Input(-1, PlayerInput.keys(0))));
        rejectFromClient(inputs(0, new Message.Input(Integer.MAX_VALUE, PlayerInput.keys(0))));
        rejectFromClient(inputs(0, new Message.Input(1, PlayerInput.keys(InputButtons.ALL + 1))));
        rejectFromClient(inputs(0, new Message.Input(1, PlayerInput.keys(-1))));
        rejectFromClient(inputs(-1, new Message.Input(1, PlayerInput.keys(0))));
        rejectFromClient(inputs(0, new Message.Input(1, new PlayerInput(0, -1, 0, 0))));
        rejectFromClient(inputs(0, new Message.Input(1, new PlayerInput(0, 4096, 0, 0))));
        rejectFromClient(inputs(0, new Message.Input(1, new PlayerInput(0, 0, -1, 0))));
        rejectFromClient(inputs(0, new Message.Input(1, new PlayerInput(0, 0, 0, -1))));
        rejectFromClient(inputs(0));
        rejectFromClient(MessageCodec.encode(new Message.Inputs(1, 0,
                Collections.nCopies(MessageCodec.MAX_INPUTS + 1, new Message.Input(1, PlayerInput.keys(0))))));
        rejectFromClient(new byte[MessageCodec.MAX_MESSAGE_BYTES + 1]);
        rejectFromClient(new byte[] {99});
    }

    @Test
    void rejectsInvalidNames() {
        for (String name : List.of("", " ", " Anna", "Anna ", "An\nna", "<b>", "12345678901234567", "\uD83D\uDE00")) {
            rejectFromClient(MessageCodec.encode(new Message.Hello(MessageCodec.PROTOCOL_VERSION, 0, name, PLAYER,
                    PUBLIC_KEY)));
        }
    }

    /** Auch ein künftiger Client mit anderem Aufbau muss erfahren, dass nur die Version nicht passt. */
    @Test
    void helloOfOtherVersionIsReadable() throws ProtocolException {
        byte[] bytes = ByteBuffer.allocate(40).put((byte) 1).putInt(99).array();
        assertEquals(new Message.Hello(99, 0, "", new UUID(0, 0), ""), MessageCodec.decodeFromClient(bytes));
    }

    @Test
    void snapshotDifferenceRestoresFullState() {
        PlayerState moved = STATE.movedTo(13, -3.25f, Direction.RIGHT, true);
        EnemyState hurt = new EnemyState(1, 1500, 0, 2048, EnemyAction.HURT, 123_460, 40);
        WorldState base = new WorldState(Map.of(1, STATE, 2, STATE, 3, STATE), Map.of(1, ENEMY, 2, ENEMY), Map.of());
        WorldState current = new WorldState(Map.of(1, STATE, 3, moved, 4, STATE), Map.of(1, hurt), Map.of(5, SHOT));
        Message.Snapshot snapshot = Message.Snapshot.between(1, 5, base, 9, current, 1);
        assertEquals(Set.of(3, 4), snapshot.players().changed().keySet());
        assertEquals(List.of(2), snapshot.players().removed());
        assertEquals(List.of(2), snapshot.enemies().removed());
        assertEquals(current, snapshot.applyTo(base));
    }

    /** UDP-Pakete über dieser Größe würden unterwegs zerlegt oder verworfen. */
    @Test
    void fullestSnapshotAndInputsFitIntoOnePacket() throws ProtocolException {
        WorldState base = new WorldState(numbered(100, MessageCodec.MAX_PLAYERS, STATE),
                numbered(200, MessageCodec.MAX_ENEMIES, ENEMY), numbered(300, MessageCodec.MAX_PROJECTILES, SHOT));
        WorldState current = new WorldState(numbered(1, MessageCodec.MAX_PLAYERS, STATE),
                numbered(1, MessageCodec.MAX_ENEMIES, ENEMY), numbered(1, MessageCodec.MAX_PROJECTILES, SHOT));
        Message.Snapshot snapshot = Message.Snapshot.between(1, 1, base, 3, current, 9);
        byte[] bytes = MessageCodec.encode(snapshot);
        assertTrue(bytes.length <= MessageCodec.MAX_MESSAGE_BYTES, bytes.length + " Bytes");
        assertEquals(snapshot, MessageCodec.decodeFromServer(bytes));
        assertTrue(MessageCodec.encode(FROM_CLIENT.getLast()).length <= MessageCodec.MAX_MESSAGE_BYTES);
    }

    @Test
    void rejectsInvalidServerValues() {
        rejectPlayer(STATE.movedTo(Float.NaN, 0, Direction.UP, false));
        rejectPlayer(STATE.withHealth(-1));
        rejectPlayer(STATE.withHealth(Float.POSITIVE_INFINITY));
        rejectPlayer(STATE.withRevival(101));
        rejectPlayer(STATE.acting(PlayerAction.ATTACK, -1, 0));
        rejectPlayer(STATE.acting(PlayerAction.ATTACK, 0, 4096));
        rejectPlayer(STATE.holding(-1));
        rejectFromServer(snapshot(numbered(1, MessageCodec.MAX_PLAYERS + 1, STATE), Map.of(), Map.of()));
        rejectFromServer(snapshot(Map.of(), numbered(1, MessageCodec.MAX_ENEMIES + 1, ENEMY), Map.of()));
        rejectFromServer(snapshot(Map.of(), Map.of(), numbered(1, MessageCodec.MAX_PROJECTILES + 1, SHOT)));
        rejectFromServer(snapshot(Map.of(), Map.of(1, new EnemyState(0, 0, 0, 0, EnemyAction.IDLE, 0, 101)),
                Map.of()));
        rejectFromServer(snapshot(Map.of(), Map.of(), Map.of(1, new ProjectileState(0, 0, 0, 0, 0, 4, 0))));
        rejectFromServer(MessageCodec.encode(new Message.Snapshot(1, 2, 2, 1, Delta.none(), Delta.none(), Delta.none())));
        rejectFromServer(MessageCodec.encode(new Message.Hit(true, 1, 1, 0, 0, -1, false, false)));
        rejectFromServer(MessageCodec.encode(new Message.PlayerJoined(1, 4, "Anna")));
        rejectFromServer(new byte[] {66, 100});
        rejectFromServer(MessageCodec.encode(new Message.EnterArea(-1, 0, 0, STATE)));
        rejectFromServer(MessageCodec.encode(new Message.EnterArea(1, 7, 0, STATE)));
        rejectFromServer(MessageCodec.encode(new Message.TileChanged(-1, 0, TileType.PATH)));
        rejectFromServer(new byte[] {71, 0, 1, 0, 1, 100});
        rejectFromServer(MessageCodec.encode(new Message.Progress(0, 0)));
        rejectFromServer(MessageCodec.encode(new Message.Progress(1, 7)));
        rejectFromServer(MessageCodec.encode(new Message.NodesCompleted(List.of())));
        rejectFromServer(MessageCodec.encode(new Message.NodesCompleted(List.of(NODE, 0))));
        rejectFromServer(MessageCodec.encode(new Message.NodesCompleted(
                Collections.nCopies(MessageCodec.MAX_COMPLETED_NODES + 1, NODE))));
        rejectFromServer(MessageCodec.encode(new Message.NodePinged(1, 0)));
        rejectFromServer(MessageCodec.encode(new Message.ReadyCheck(NODE, 1, 50, 16)));
        rejectFromServer(MessageCodec.encode(new Message.DungeonEnded(DungeonResult.COMPLETED, NODE, -1, 0, 0, 0, 0,
                Resources.NONE, Resources.NONE, Resources.NONE)));
        rejectFromServer(MessageCodec.encode(new Message.Purse(-1, 0)));
        rejectFromServer(MessageCodec.encode(new Message.Purse(Resources.MAX + 1, 0)));
        rejectFromServer(MessageCodec.encode(new Message.Purse(1, -1)));
        rejectFromServer(MessageCodec.encode(new Message.Loot(Float.NaN, 0, 0, Resources.NONE)));
        byte[] status = MessageCodec.encode(new Message.BaseStatus(new BaseState(List.of(0, 0, 0, 0, 0, 0),
                Resources.NONE)));
        status[1] = BuildingType.MAX_LEVEL + 1;
        rejectFromServer(status);
    }

    @Test
    void rejectsInvalidBaseRequests() {
        rejectFromClient(MessageCodec.encode(new Message.Upgrade(BuildingType.FORGE, 0)));
        rejectFromClient(MessageCodec.encode(new Message.Upgrade(BuildingType.FORGE, BuildingType.MAX_LEVEL + 1)));
        rejectFromClient(new byte[] {7, (byte) BuildingType.values().length, 1});
        rejectFromClient(MessageCodec.encode(new Message.Trade(Resource.CORE, true)));
        rejectFromClient(new byte[] {8, 9, 1});
        rejectFromClient(new byte[] {8, 0, 2});
    }

    @Test
    void loginNeedsTheSecretKey() {
        KeyPair own = LoginKey.generate();
        KeyPair other = LoginKey.generate();
        String key = LoginKey.encode(own.getPublic().getEncoded());
        String nonce = LoginKey.encode(new byte[] {1, 2, 3});
        assertEquals(LoginKey.PUBLIC_KEY_BYTES, own.getPublic().getEncoded().length);
        String signature = LoginKey.sign(own.getPrivate(), PLAYER, nonce);
        assertTrue(LoginKey.verify(key, PLAYER, nonce, signature));
        assertFalse(LoginKey.verify(key, new UUID(0, 1), nonce, signature));
        assertFalse(LoginKey.verify(key, PLAYER, LoginKey.encode(new byte[] {1, 2, 4}), signature));
        assertFalse(LoginKey.verify(key, PLAYER, nonce, LoginKey.sign(other.getPrivate(), PLAYER, nonce)));
        assertFalse(LoginKey.verify(PUBLIC_KEY, PLAYER, nonce, signature));
    }

    @Test
    void rejectsInvalidDungeonRequests() {
        // Basis, Spur außerhalb der Karte, negative Nummer und zu hohes Level.
        for (int node : new int[] {0, 3, MapNode.idOf(5, 7), -5, Integer.MIN_VALUE,
            MapNode.idOf(WorldMap.MAX_LEVEL + 1, 0), Integer.MAX_VALUE}) {
            rejectFromClient(MessageCodec.encode(new Message.StartDungeon(node)));
            rejectFromClient(MessageCodec.encode(new Message.PingNode(node)));
        }
        rejectFromClient(new byte[] {4, 2});
        assertThrows(IllegalArgumentException.class, () -> MessageCodec.parseLevel("0"));
        assertThrows(IllegalArgumentException.class, () -> MessageCodec.parseLevel("x"));
        assertEquals(12, MessageCodec.parseLevel("12"));
    }

    /** Beliebige Bytes dürfen nur eine gültige Nachricht oder eine ProtocolException ergeben. */
    @Test
    void randomBytesNeverCrash() {
        SplitMix64 random = new SplitMix64(99);
        byte[] types = {1, 2, 3, 4, 5, 6, 7, 8, 64, 65, 66, 67, 68, 69, 70, 71, 72, 73, 74, 75, 76, 77, 78, 79, 80, 81};
        int rejected = 0;
        for (int i = 0; i < 50_000; i++) {
            ByteBuffer buffer = ByteBuffer.allocate(48);
            while (buffer.hasRemaining()) {
                buffer.putLong(random.nextLong());
            }
            byte[] bytes = Arrays.copyOf(buffer.array(), random.nextInt(1, 48));
            bytes[0] = types[random.nextInt(types.length)];
            try {
                if (i % 2 == 0) {
                    MessageCodec.decodeFromClient(bytes);
                } else {
                    MessageCodec.decodeFromServer(bytes);
                }
            } catch (ProtocolException e) {
                rejected++;
            }
        }
        assertTrue(rejected > 40_000);
    }

    private static <T> Map<Integer, T> numbered(int first, int count, T value) {
        return IntStream.range(first, first + count).boxed().collect(Collectors.toMap(id -> id, id -> value));
    }

    private static byte[] snapshot(Map<Integer, PlayerState> players, Map<Integer, EnemyState> enemies,
                                   Map<Integer, ProjectileState> projectiles) {
        return MessageCodec.encode(Message.Snapshot.between(1, 0, WorldState.EMPTY, 2,
                new WorldState(players, enemies, projectiles), 1));
    }

    private static void rejectPlayer(PlayerState state) {
        rejectFromServer(snapshot(Map.of(1, state), Map.of(), Map.of()));
    }

    private static byte[] inputs(int snapshotTick, Message.Input... inputs) {
        return MessageCodec.encode(new Message.Inputs(1, snapshotTick, List.of(inputs)));
    }

    private static void rejectFromClient(byte[] bytes) {
        assertThrows(ProtocolException.class, () -> MessageCodec.decodeFromClient(bytes));
    }

    private static void rejectFromServer(byte[] bytes) {
        assertThrows(ProtocolException.class, () -> MessageCodec.decodeFromServer(bytes));
    }
}
