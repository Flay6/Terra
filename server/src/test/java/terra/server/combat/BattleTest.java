package terra.server.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import terra.server.entity.Enemy;
import terra.server.entity.ServerPlayer;
import terra.server.net.Interest;
import terra.shared.core.GameConstants;
import terra.shared.data.BalancingConfig;
import terra.shared.data.EnemyConfig;
import terra.shared.data.GameData;
import terra.shared.entity.EnemyAction;
import terra.shared.entity.EnemyState;
import terra.shared.entity.InputButtons;
import terra.shared.entity.PlayerInput;
import terra.shared.entity.PlayerMovement;
import terra.shared.entity.PlayerState;
import terra.shared.entity.PlayerStats;
import terra.shared.entity.ProjectileState;
import terra.shared.net.Message;
import terra.shared.net.MessageCodec;
import terra.shared.world.BaseMapGenerator;
import terra.shared.world.TileMap;
import terra.shared.world.TileType;

/** Kampfregeln auf einer leeren Wiese, gespielt Tick für Tick wie im Server. */
class BattleTest {
    private static final GameData FULL = GameData.load();
    private static final GameData DATA = withoutCamps();
    private static final int THORNLING = 0;
    private static final int SPORELING = 1;
    private static final int SWORD = 0;
    private static final int BOW = 1;
    private static final int STAFF = 2;
    private static final int LEFT_AIM = 2048;
    private static final int SIZE = 100;
    private static final float START = 800;

    private TileMap map = meadow(-1);
    private PlayerMovement movement = new PlayerMovement(map, DATA);
    private Battle battle = new Battle(map, DATA, movement, 1);
    private final List<ServerPlayer> players = new ArrayList<>();
    private final Map<ServerPlayer, PlayerInput> keys = new HashMap<>();
    private final List<Message.Hit> hits = new ArrayList<>();
    private int tick;
    private int lag;

    @Test
    void meleeEnemyAnnouncesItsAttack() {
        ServerPlayer player = join(START, START);
        Enemy enemy = battle.spawn(THORNLING, START + 90, START);
        EnemyConfig config = enemy.config();
        int windup = 0;
        while (hits.isEmpty() && tick < 600) {
            step(1);
            windup = enemy.state().action() == EnemyAction.WINDUP ? windup + 1 : hits.isEmpty() ? 0 : windup;
        }
        assertEquals(1, hits.size());
        assertEquals(config.windupTicks(), windup);
        Message.Hit hit = hits.getFirst();
        assertFalse(hit.onEnemy());
        assertEquals(player.id(), hit.targetId());
        assertEquals(enemy.damage(), hit.amount(), enemy.damage() * 0.11);
        assertEquals(DATA.player().health() - hit.amount(), player.state().health(), 0.01f);
    }

    @Test
    void steppingAsideOrDodgingAvoidsTheAttack() {
        ServerPlayer player = join(START, START);
        Enemy enemy = battle.spawn(THORNLING, START + 40, START);
        waitForWindup(enemy);
        hold(player, new PlayerInput(InputButtons.LEFT, 0, 0, 0));
        step(enemy.config().windupTicks() + 5);
        assertTrue(hits.isEmpty(), "weggelaufen");

        hold(player, PlayerInput.NONE);
        waitForWindup(enemy);
        step(enemy.config().windupTicks() - 6);
        hold(player, PlayerInput.keys(InputButtons.DODGE | InputButtons.RIGHT));
        step(1);
        hold(player, PlayerInput.NONE);
        step(12);
        assertTrue(hits.isEmpty(), "durch den Schlag gerollt");
    }

    @Test
    void rangedEnemyKeepsDistanceAndShoots() {
        ServerPlayer player = join(START, START);
        Enemy enemy = battle.spawn(SPORELING, START + 50, START);
        boolean shot = false;
        for (int i = 0; i < 600; i++) {
            step(1);
            shot |= visibleShots(player).values().stream().anyMatch(ProjectileState::isHostile);
        }
        assertTrue(shot);
        assertTrue(hits.stream().anyMatch(hit -> !hit.onEnemy()));
        assertTrue(distance(enemy, player) >= enemy.config().keepDistance() - 5, "nur " + distance(enemy, player));
    }

    @Test
    void weaponsReachDifferentlyFar() {
        assertEquals(1, hitsOf(SWORD, InputButtons.ATTACK, 35).size());
        assertEquals(0, hitsOf(SWORD, InputButtons.ATTACK, 90).size());
        assertEquals(1, hitsOf(STAFF, InputButtons.ATTACK, 170).size());
        assertEquals(0, hitsOf(STAFF, InputButtons.ATTACK, 260).size());
        assertEquals(1, hitsOf(BOW, InputButtons.ATTACK, 300).size());
    }

    @Test
    void specialAttacksHitSeveralEnemies() {
        assertEquals(1, hitsOf(BOW, InputButtons.ATTACK, 220, 260).size());
        assertEquals(2, hitsOf(BOW, InputButtons.SPECIAL, 220, 260).size());
        assertEquals(1, hitsOf(STAFF, InputButtons.ATTACK, 120, 145).size());
        assertEquals(2, hitsOf(STAFF, InputButtons.SPECIAL, 120, 145).size());
        assertEquals(2, hitsOf(SWORD, InputButtons.SPECIAL, 35, -35).size());
        assertEquals(1, hitsOf(SWORD, InputButtons.ATTACK, 35, -35).size());
    }

    @Test
    void rocksStopShots() {
        reset(meadow((int) (START + 80) / 16));
        assertEquals(0, attack(BOW, InputButtons.ATTACK, 220).size());
    }

    @Test
    void hitPushesEnemyBackAndMakesItAngry() {
        ServerPlayer player = join(START, START);
        Enemy enemy = battle.spawn(THORNLING, START + 250, START);
        hold(player, new PlayerInput(InputButtons.ATTACK, 0, BOW, 0));
        step(1);
        hold(player, new PlayerInput(0, 0, BOW, 0));
        float before = enemy.x();
        while (hits.isEmpty() && tick < 200) {
            step(1);
        }
        step(8);
        assertTrue(enemy.x() > before + 4);
        step(120);
        assertTrue(enemy.x() < before - 20, "kommt näher");
    }

    @Test
    void enemyPrefersWhoeverHurtItMost() {
        ServerPlayer near = join(START - 70, START);
        ServerPlayer far = join(START + 110, START);
        Enemy enemy = battle.spawn(THORNLING, START, START);
        step(5);
        assertTrue(enemy.x() < START, "geht zuerst zum Nächsten");
        enemy.hurt(far.id(), enemy.maxHealth() * 0.6, 0, 0, false);
        step(60);
        assertTrue(Math.hypot(enemy.x() - far.state().x(), 0) < Math.hypot(enemy.x() - near.state().x(), 0));
    }

    @Test
    void enemyReturnsHomeAndRecovers() {
        ServerPlayer player = join(START, START);
        Enemy enemy = battle.spawn(THORNLING, START - 60, START);
        step(1);
        enemy.hurt(player.id(), 20, 0, 0, false);
        hold(player, PlayerInput.keys(InputButtons.RIGHT));
        step(900);
        assertTrue(Math.hypot(enemy.x() - (START - 60), enemy.y() - START) < 60);
        assertEquals(enemy.maxHealth(), enemy.health());
    }

    /** Gezählt wird, was der Spieler gesehen hat, aber höchstens 400 ms zurück. */
    @Test
    void hitsAreCheckedAgainstWhatThePlayerSaw() {
        assertTrue(hitsAfterEnemyLeft(3, 10));
        assertTrue(hitsAfterEnemyLeft(18, 22));
        assertFalse(hitsAfterEnemyLeft(3, 0));
        assertFalse(hitsAfterEnemyLeft(28, 60));
    }

    @Test
    void playersNeverHurtEachOther() {
        ServerPlayer first = join(START, START);
        ServerPlayer second = join(START + 20, START);
        for (int weapon = 0; weapon < DATA.weapons().size(); weapon++) {
            hold(first, new PlayerInput(InputButtons.SPECIAL, 0, weapon, 0));
            hold(second, new PlayerInput(InputButtons.ATTACK, LEFT_AIM, weapon, 0));
            step(200);
        }
        assertTrue(hits.isEmpty());
        assertEquals(DATA.player().health(), second.state().health());
    }

    @Test
    void teammateRevivesOnlyWithoutInterruption() {
        ServerPlayer downed = join(START, START);
        ServerPlayer helper = join(START + 20, START);
        downed.hurt(1e9, tick, 0);
        assertTrue(downed.state().isDowned());
        hold(helper, PlayerInput.keys(InputButtons.INTERACT));
        step(100);
        assertTrue(downed.state().revival() > 50);
        hold(helper, PlayerInput.NONE);
        step(1);
        assertEquals(0, downed.state().revival());
        hold(helper, PlayerInput.keys(InputButtons.INTERACT));
        step(121);
        assertFalse(downed.state().isDowned());
        assertEquals(DATA.player().health() * DATA.player().recovery().reviveHealth(), downed.state().health(), 0.01f);
    }

    @Test
    void withoutHelpThePlayerReturnsAfter30Seconds() {
        ServerPlayer downed = join(START, START);
        join(START + 300, START);
        hold(downed, PlayerInput.keys(InputButtons.RIGHT));
        step(60);
        downed.hurt(1e9, tick, 0);
        step(29 * 60);
        assertTrue(downed.state().isDowned());
        step(2 * 60);
        assertFalse(downed.state().isDowned());
        assertEquals(DATA.player().health(), downed.state().health());
    }

    @Test
    void wholeGroupReturnsSoonAfterDefeat() {
        ServerPlayer first = join(START, START);
        ServerPlayer second = join(START + 20, START);
        first.hurt(1e9, tick, 0);
        second.hurt(1e9, tick, 0);
        step(60);
        assertTrue(first.state().isDowned() && second.state().isDowned());
        step(3 * 60);
        assertFalse(first.state().isDowned() || second.state().isDowned());
    }

    @Test
    void healthReturnsAfterAPause() {
        ServerPlayer player = join(START, START);
        player.hurt(50, tick, 0);
        step(4 * 60);
        assertEquals(50, player.state().health(), 0.01f);
        step(10 * 60);
        assertEquals(DATA.player().health(), player.state().health());
    }

    @Test
    void enemiesGetTougherWithMorePlayers() {
        join(START, START);
        Enemy enemy = battle.spawn(THORNLING, 200, 200);
        step(1);
        double alone = enemy.maxHealth();
        join(START + 20, START);
        step(1);
        assertEquals(alone * 1.6, enemy.maxHealth(), 1e-6);
        assertEquals(enemy.maxHealth(), enemy.health(), 1e-6);
        players.removeLast();
        step(1);
        assertEquals(alone, enemy.maxHealth(), 1e-6);
    }

    @Test
    void onlyNearbyAndNotTooManyEnemiesAreSent() {
        ServerPlayer player = join(START, START);
        for (int i = 0; i < 40; i++) {
            battle.spawn(THORNLING, START - 300 + i * 15, START + 200);
        }
        Enemy nearest = battle.spawn(SPORELING, START + 30, START);
        Enemy far = battle.spawn(SPORELING, 100, 100);
        Map<Integer, EnemyState> visible = battle.visibleEnemies(player.state(), new Interest(player.state(), map));
        assertEquals(MessageCodec.MAX_ENEMIES, visible.size());
        assertTrue(visible.containsKey(nearest.id()));
        assertFalse(visible.containsKey(far.id()));
    }

    @Test
    void startIsSafeAndCampsAppearOnEveryMap() {
        for (long seed = 0; seed < 12; seed++) {
            map = BaseMapGenerator.generate(seed);
            movement = new PlayerMovement(map, FULL);
            battle = new Battle(map, FULL, movement, seed);
            players.clear();
            hits.clear();
            join(map.spawnX(), map.spawnY());
            step(20 * 60);
            assertTrue(hits.isEmpty(), "Seed " + seed);
            assertTrue(battle.enemies().size() >= 15, "Seed " + seed + ": " + battle.enemies().size());
            for (Enemy enemy : battle.enemies()) {
                assertFalse(map.isSolid((int) enemy.x() / 16, (int) enemy.y() / 16));
            }
        }
    }

    @Test
    void clearedCampStaysEmptyForAWhile() {
        Camp camp = new Camp(5, 5);
        assertTrue(camp.isReady(0));
        Enemy enemy = battle.spawn(THORNLING, 88, 88);
        camp.enemies().add(enemy);
        assertFalse(camp.isReady(10));
        camp.remove(enemy, 100, 50);
        assertFalse(camp.isReady(149));
        assertTrue(camp.isReady(150));
    }

    private boolean hitsAfterEnemyLeft(int ticksBeforeHit, int newLag) {
        reset(meadow(-1));
        ServerPlayer player = join(START, START);
        Enemy enemy = battle.spawn(THORNLING, START + 30, START);
        int windup = DATA.weapons().get(SWORD).attack().windupTicks();
        step(40);
        hits.clear();
        lag = newLag;
        int attackAt = 30 - windup;
        for (int i = 1; i <= 30; i++) {
            if (i == 30 - ticksBeforeHit) {
                enemy.shift(map, 200, 0);
            }
            hold(player, new PlayerInput(i == attackAt ? InputButtons.ATTACK : 0, 0, SWORD, 0));
            step(1);
        }
        return hits.stream().anyMatch(Message.Hit::onEnemy);
    }

    private List<Message.Hit> hitsOf(int weapon, int button, int... distances) {
        reset(meadow(-1));
        return attack(weapon, button, distances);
    }

    /** Ein einziger Angriff nach rechts auf Gegner in den angegebenen Abständen. */
    private List<Message.Hit> attack(int weapon, int button, int... distances) {
        ServerPlayer player = join(START, START);
        for (int distance : distances) {
            battle.spawn(THORNLING, START + distance, START);
        }
        hold(player, new PlayerInput(button, 0, weapon, 0));
        step(1);
        hold(player, new PlayerInput(0, 0, weapon, 0));
        step(100);
        return hits.stream().filter(Message.Hit::onEnemy).toList();
    }

    private void waitForWindup(Enemy enemy) {
        for (int i = 0; i < 600 && enemy.state().action() != EnemyAction.WINDUP; i++) {
            step(1);
        }
        assertEquals(EnemyAction.WINDUP, enemy.state().action());
    }

    private Map<Integer, ProjectileState> visibleShots(ServerPlayer player) {
        return battle.visibleProjectiles(player.state(), new Interest(player.state(), map));
    }

    private static double distance(Enemy enemy, ServerPlayer player) {
        return Math.hypot(enemy.x() - player.state().x(), enemy.y() - player.state().y());
    }

    @Test
    void downedPlayersStayOutInDungeonUntilDefeat() {
        battle = Battle.inDungeon(map, DATA, movement, 1, 1);
        ServerPlayer first = join(START, START);
        ServerPlayer second = join(START + 300, START);
        step(1);
        battle.trap(first, 1e6);
        int downTicks = GameConstants.ticks(DATA.player().recovery().downSeconds());
        step(downTicks - 5);
        assertTrue(first.state().isDowned());
        step(10);
        assertTrue(first.state().isDead());
        assertFalse(battle.isDefeated());
        battle.trap(second, 1e6);
        step(5 * GameConstants.TICKS_PER_SECOND);
        assertTrue(battle.isDefeated());
        assertTrue(first.state().isOut() && second.state().isOut());
    }

    @Test
    void statsOfThePlayerDecideDamageAndHealing() {
        ServerPlayer player = join(START, START);
        player.setStats(new PlayerStats(200, 50, 100));
        hold(player, new PlayerInput(InputButtons.ATTACK, 0, SWORD, 0));
        battle.spawn(THORNLING, START + 30, START);
        step(40);
        double normal = DATA.player().attack() * DATA.weapons().get(SWORD).attack().damage();
        assertTrue(hits.stream().anyMatch(hit -> hit.onEnemy() && hit.amount() > 2.5 * normal), hits.toString());
        player.refresh(DATA.player());
        assertEquals(200, player.state().health());
        player.hurt(150, tick, 0);
        player.restore(0, 2);
        player.drinkPotion(0.4, tick, 60);
        assertEquals(130, player.state().health(), 1e-3);
        player.drinkPotion(0.4, tick + 59, 60);
        assertEquals(1, player.potions(), "Pause eingehalten");
        player.drinkPotion(0.4, tick + 60, 60);
        assertEquals(200, player.state().health());
        assertEquals(0, player.potions());
    }

    @Test
    void enemiesAndTrapsGrowWithDungeonLevel() {
        double previousHealth = 0;
        float previousHit = 0;
        for (int level : new int[] {1, 10, 100, 1000, 10_000}) {
            reset(meadow(-1));
            battle = Battle.inDungeon(map, DATA, movement, 1, level);
            ServerPlayer player = join(START, START);
            step(1);
            battle.addGroup(List.of(new float[] {START + 400, START}), 1);
            battle.addGroup(List.of(new float[] {START + 440, START}), 2);
            List<Enemy> enemies = List.copyOf(battle.enemies());
            assertEquals(2, enemies.getLast().maxHealth() / enemies.getFirst().maxHealth(), 1e-6);
            assertTrue(enemies.getFirst().maxHealth() > previousHealth);
            previousHealth = enemies.getFirst().maxHealth();
            battle.trap(player, 1);
            step(1);
            assertTrue(hits.getFirst().amount() > previousHit && Float.isFinite(hits.getFirst().amount()));
            previousHit = hits.getFirst().amount();
        }
    }

    private ServerPlayer join(float x, float y) {
        int number = players.size();
        ServerPlayer player = new ServerPlayer(number + 1, number, "Anna", PlayerState.spawn(x, y, DATA.player()),
                new PlayerStats(DATA.player().health(), DATA.player().attack(), DATA.player().defense()));
        players.add(player);
        keys.put(player, PlayerInput.NONE);
        return player;
    }

    private void hold(ServerPlayer player, PlayerInput input) {
        keys.put(player, input);
    }

    private void step(int count) {
        for (int i = 0; i < count; i++) {
            tick++;
            battle.begin(tick, List.copyOf(players));
            for (ServerPlayer player : players) {
                player.receive(new Message.Input(tick, keys.get(player).seenAt(Math.max(0, tick - lag))));
                player.tick(movement, battle::release);
            }
            battle.tick();
            hits.addAll(battle.drainHits());
        }
    }

    private void reset(TileMap newMap) {
        map = newMap;
        movement = new PlayerMovement(map, DATA);
        battle = new Battle(map, DATA, movement, 1);
        players.clear();
        hits.clear();
        tick = 0;
        lag = 0;
    }

    /** Wiese, auf Wunsch mit einer Felswand in einer Spalte. */
    private static TileMap meadow(int wallX) {
        TileType[] tiles = new TileType[SIZE * SIZE];
        Arrays.fill(tiles, TileType.GRASS);
        for (int y = 0; y < SIZE && wallX >= 0; y++) {
            tiles[y * SIZE + wallX] = TileType.ROCK;
        }
        return new TileMap(SIZE, SIZE, tiles, 1, 1);
    }

    private static GameData withoutCamps() {
        BalancingConfig old = FULL.balancing();
        return new GameData(FULL.player(), FULL.world(), FULL.weapons(), FULL.projectiles(), FULL.enemies(),
                new BalancingConfig(old.healthGrowth(), old.healthPower(), old.damageGrowth(), old.damagePower(),
                        old.growthEndLevel(), old.damageVariance(), old.coopHealth(), old.coopEnemies(), 0,
                        old.campSize(), old.campRespawnSeconds()), FULL.dungeon(), FULL.worldMap(), FULL.base(), FULL.loot());
    }
}
