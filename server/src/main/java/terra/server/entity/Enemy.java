package terra.server.entity;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

import terra.shared.core.Angles;
import terra.shared.core.GameConstants;
import terra.shared.data.EnemyConfig;
import terra.shared.entity.EnemyAction;
import terra.shared.entity.EnemyState;
import terra.shared.entity.PlayerState;
import terra.shared.net.MessageCodec;
import terra.shared.world.Collision;
import terra.shared.world.Pathfinder.Tile;
import terra.shared.world.TileMap;

/** Gegner mit Zustandsautomat: ruhen, verfolgen, ausholen, erholen, zurückweichen, heimkehren. */
public final class Enemy {
    private enum Mode {
        REST,
        CHASE,
        WINDUP,
        RECOVER,
        HURT,
        RETURN
    }

    /** So weit zurück kennt der Server alte Positionen, siehe {@link #xAt}. */
    public static final int HISTORY_TICKS = 32;
    private static final int HURT_TICKS = 11;
    private static final float KNOCKBACK_DECAY = 0.86f;
    private static final float KNOCKBACK_END = 4;
    /** Weiter entfernt sich kein Gegner von seinem Lager. */
    private static final float LEASH = 460;
    private static final float HOME_RADIUS = 10;
    private static final float WANDER_RADIUS = 36;
    private static final float WANDER_SPEED = 0.35f;
    private static final float RETURN_SPEED = 1.5f;
    /** Ein einmal entdeckter Spieler wird bis zum Doppelten der Sichtweite verfolgt. */
    private static final float PURSUIT = 2;
    /** Wer das gesamte Leben als Schaden verursacht hat, zählt um so viele Pixel näher. */
    private static final double THREAT_PIXELS = 260;
    private static final int REPATH_TICKS = 24;
    private static final int MAX_PATH_TILES = 1800;
    private static final float CHECK_STEP = 5;

    private final int id;
    private final int type;
    private final EnemyConfig config;
    private final double damage;
    private final float homeX;
    private final float homeY;
    private final float[] pastX = new float[HISTORY_TICKS];
    private final float[] pastY = new float[HISTORY_TICKS];
    private final int firstTick;
    private final Map<Integer, Double> threat = new HashMap<>();
    private Deque<Tile> path = new ArrayDeque<>();
    private int nextPathTick;
    /** Besonders zähe Gegner haben mehr als 1. */
    private final double toughness;
    private double maxHealth;
    private double health;
    private float x;
    private float y;
    private float pushX;
    private float pushY;
    private float wanderX;
    private float wanderY;
    private int aim;
    private Mode mode = Mode.REST;
    private int modeTicks;
    private int cooldown;
    private int targetId;
    private int lastTick;
    private boolean moved;
    private EnemyAction action = EnemyAction.IDLE;
    private int actionStart;

    public Enemy(int id, int type, EnemyConfig config, double toughness, double maxHealth, double damage,
                 float x, float y, int tick) {
        this.id = id;
        this.type = type;
        this.config = config;
        this.toughness = toughness;
        this.maxHealth = maxHealth;
        this.health = maxHealth;
        this.damage = damage;
        this.x = x;
        this.y = y;
        this.homeX = x;
        this.homeY = y;
        this.wanderX = x;
        this.wanderY = y;
        this.aim = Angles.STEPS * 3 / 4;
        this.firstTick = tick;
        this.actionStart = tick;
        remember(tick);
    }

    public int id() {
        return id;
    }

    public EnemyConfig config() {
        return config;
    }

    public double damage() {
        return damage;
    }

    public double health() {
        return health;
    }

    public double maxHealth() {
        return maxHealth;
    }

    public double toughness() {
        return toughness;
    }

    public boolean isDead() {
        return health <= 0;
    }

    public float x() {
        return x;
    }

    public float y() {
        return y;
    }

    public int aim() {
        return aim;
    }

    /** Position zu einem früheren Tick, begrenzt auf die gemerkte Zeit. */
    public float xAt(int tick) {
        return pastX[slot(tick)];
    }

    public float yAt(int tick) {
        return pastY[slot(tick)];
    }

    public EnemyState state() {
        int percent = (int) Math.clamp(Math.ceil(health / maxHealth * 100), 1, 100);
        return new EnemyState(type, MessageCodec.roundPosition(x), MessageCodec.roundPosition(y), aim,
                action, actionStart, percent);
    }

    /** Neues Höchstleben, wenn sich die Spielerzahl ändert. Der Anteil bleibt gleich. */
    public void rescale(double newMaxHealth) {
        health = health / maxHealth * newMaxHealth;
        maxHealth = newMaxHealth;
    }

    /**
     * Treffer eines Spielers.
     *
     * @param push      Tempo des Rückstoßes in Pixeln pro Sekunde
     * @param interrupt bricht auch einen angekündigten Angriff ab
     */
    public void hurt(int playerId, double amount, int direction, float push, boolean interrupt) {
        health -= amount;
        alert(playerId, amount);
        pushX = Angles.cos(direction) * push * config.knockbackFactor();
        pushY = Angles.sin(direction) * push * config.knockbackFactor();
        // Ein gewöhnlicher Treffer stoppt das Ausholen nicht, sonst käme der Gegner nie zum Zug.
        if (mode != Mode.RETURN && (mode != Mode.WINDUP || interrupt)) {
            enter(Mode.HURT);
        }
    }

    /** Macht auf einen Spieler aufmerksam, zum Beispiel durch einen Treffer bei einem Nachbarn. */
    public void alert(int playerId, double amount) {
        if (mode == Mode.RETURN) {
            return;
        }
        threat.merge(playerId, amount, Double::sum);
        if (mode == Mode.REST) {
            enter(Mode.CHASE);
        }
    }

    public void tick(EnemyWorld world) {
        moved = false;
        modeTicks++;
        cooldown = Math.max(0, cooldown - 1);
        slide(world.map());
        switch (mode) {
            case REST -> rest(world);
            case CHASE -> chase(world);
            case WINDUP -> windUp(world);
            case RECOVER -> {
                if (modeTicks >= config.recoverTicks()) {
                    cooldown = config.cooldownTicks();
                    enter(Mode.CHASE);
                }
            }
            case HURT -> {
                if (modeTicks >= HURT_TICKS) {
                    enter(Mode.CHASE);
                }
            }
            case RETURN -> goHome(world);
        }
    }

    /** Nach allen Verschiebungen des Ticks aufrufen. */
    public void finishTick(int tick) {
        EnemyAction visible = switch (mode) {
            case WINDUP -> EnemyAction.WINDUP;
            case RECOVER -> EnemyAction.RECOVER;
            case HURT -> EnemyAction.HURT;
            case REST, CHASE, RETURN -> moved ? EnemyAction.WALK : EnemyAction.IDLE;
        };
        if (visible != action || modeTicks == 0) {
            action = visible;
            actionStart = tick;
        }
        remember(tick);
    }

    /** Verschiebt den Gegner, feste Tiles halten ihn auf. */
    public void shift(TileMap map, float dx, float dy) {
        x = Collision.moveX(map, x, y, config.hitboxWidth(), config.hitboxHeight(), dx);
        y = Collision.moveY(map, x, y, config.hitboxWidth(), config.hitboxHeight(), dy);
    }

    private void rest(EnemyWorld world) {
        if (chooseTarget(world) != null) {
            enter(Mode.CHASE);
            return;
        }
        if (Math.hypot(wanderX - x, wanderY - y) > 3 && modeTicks % 400 < 200) {
            walk(world, wanderX, wanderY, WANDER_SPEED);
        } else if (modeTicks % 400 == 399) {
            wanderX = homeX + world.random().nextInt(-100, 100) / 100f * WANDER_RADIUS;
            wanderY = homeY + world.random().nextInt(-100, 100) / 100f * WANDER_RADIUS;
        }
    }

    private void chase(EnemyWorld world) {
        ServerPlayer target = chooseTarget(world);
        if (target == null || Math.hypot(x - homeX, y - homeY) > LEASH) {
            threat.clear();
            targetId = 0;
            enter(Mode.RETURN);
            return;
        }
        PlayerState player = target.state();
        float distance = (float) Math.hypot(player.x() - x, player.y() - y);
        boolean ranged = config.behavior() == EnemyConfig.Behavior.RANGED;
        boolean inReach = distance <= config.attackRange()
                && (!ranged || hasFreeShot(world.map(), player.x(), player.y()));
        if (inReach && cooldown == 0) {
            aim = Angles.of(player.x() - x, player.y() - y);
            enter(Mode.WINDUP);
            return;
        }
        if (!inReach) {
            walk(world, player.x(), player.y(), 1);
        } else if (distance < config.keepDistance()) {
            walkStraight(world.map(), 2 * x - player.x(), 2 * y - player.y(), 1);
        }
        aim = Angles.of(player.x() - x, player.y() - y);
    }

    private void windUp(EnemyWorld world) {
        int left = config.windupTicks() - modeTicks;
        if (left > config.aimLockTicks()) {
            ServerPlayer target = chooseTarget(world);
            if (target != null) {
                aim = Angles.of(target.state().x() - x, target.state().y() - y);
            }
        }
        if (left > 0) {
            return;
        }
        if (config.behavior() == EnemyConfig.Behavior.MELEE) {
            world.strike(this);
        } else {
            world.shoot(this);
        }
        enter(Mode.RECOVER);
    }

    private void goHome(EnemyWorld world) {
        health = Math.min(maxHealth, health + maxHealth / GameConstants.TICKS_PER_SECOND);
        if (Math.hypot(homeX - x, homeY - y) > HOME_RADIUS) {
            walk(world, homeX, homeY, RETURN_SPEED);
        } else if (health >= maxHealth) {
            enter(Mode.REST);
        }
    }

    /** Nah und gefährlich geht vor: Entfernung, verringert um den bisher erlittenen Schaden. */
    private ServerPlayer chooseTarget(EnemyWorld world) {
        ServerPlayer best = null;
        double bestScore = Double.MAX_VALUE;
        for (ServerPlayer player : world.players()) {
            PlayerState state = player.state();
            if (state.isOut()) {
                continue;
            }
            double distance = Math.hypot(state.x() - x, state.y() - y);
            double caused = threat.getOrDefault(player.id(), 0.0);
            boolean known = player.id() == targetId || caused > 0;
            if (distance > config.sight() * (known ? PURSUIT : 1)) {
                continue;
            }
            double score = distance - Math.min(1, caused / maxHealth) * THREAT_PIXELS;
            if (score < bestScore) {
                best = player;
                bestScore = score;
            }
        }
        targetId = best == null ? 0 : best.id();
        return best;
    }

    /** Geht direkt auf das Ziel zu oder auf einem gesuchten Weg um Hindernisse herum. */
    private void walk(EnemyWorld world, float goalX, float goalY, float speedFactor) {
        TileMap map = world.map();
        if (isWayFree(map, goalX, goalY)) {
            path.clear();
            nextPathTick = 0;
            walkStraight(map, goalX, goalY, speedFactor);
            return;
        }
        if (world.currentTick() >= nextPathTick) {
            path = world.pathfinder().find(tile(x), tile(y), tile(goalX), tile(goalY), MAX_PATH_TILES);
            nextPathTick = world.currentTick() + REPATH_TICKS;
        }
        while (!path.isEmpty() && Math.hypot(center(path.peek().x()) - x, center(path.peek().y()) - y) < 3) {
            path.remove();
        }
        if (!path.isEmpty()) {
            walkStraight(map, center(path.peek().x()), center(path.peek().y()), speedFactor);
        }
    }

    private void walkStraight(TileMap map, float goalX, float goalY, float speedFactor) {
        float dx = goalX - x;
        float dy = goalY - y;
        float distance = (float) Math.hypot(dx, dy);
        if (distance < 0.01f) {
            return;
        }
        float step = Math.min(distance, config.speed() * speedFactor * GameConstants.TICK_SECONDS);
        float beforeX = x;
        float beforeY = y;
        shift(map, dx / distance * step, dy / distance * step);
        moved = x != beforeX || y != beforeY;
        aim = Angles.of(dx, dy);
    }

    private boolean isWayFree(TileMap map, float goalX, float goalY) {
        int steps = (int) Math.ceil(Math.hypot(goalX - x, goalY - y) / CHECK_STEP);
        for (int i = 1; i <= steps; i++) {
            float share = (float) i / steps;
            if (!Collision.isFree(map, x + (goalX - x) * share, y + (goalY - y) * share,
                    config.hitboxWidth(), config.hitboxHeight())) {
                return false;
            }
        }
        return true;
    }

    private boolean hasFreeShot(TileMap map, float goalX, float goalY) {
        int steps = (int) Math.ceil(Math.hypot(goalX - x, goalY - y) / CHECK_STEP);
        for (int i = 1; i < steps; i++) {
            float share = (float) i / steps;
            if (map.blocksShotAt(x + (goalX - x) * share, y + (goalY - y) * share)) {
                return false;
            }
        }
        return true;
    }

    private void slide(TileMap map) {
        if (pushX == 0 && pushY == 0) {
            return;
        }
        shift(map, pushX * GameConstants.TICK_SECONDS, pushY * GameConstants.TICK_SECONDS);
        pushX *= KNOCKBACK_DECAY;
        pushY *= KNOCKBACK_DECAY;
        if (Math.hypot(pushX, pushY) < KNOCKBACK_END) {
            pushX = 0;
            pushY = 0;
        }
    }

    private void enter(Mode newMode) {
        mode = newMode;
        modeTicks = 0;
    }

    private void remember(int tick) {
        pastX[tick % HISTORY_TICKS] = x;
        pastY[tick % HISTORY_TICKS] = y;
        lastTick = tick;
    }

    private int slot(int tick) {
        int oldest = Math.max(firstTick, lastTick - HISTORY_TICKS + 1);
        return Math.clamp(tick, oldest, lastTick) % HISTORY_TICKS;
    }

    private static int tile(float position) {
        return (int) Math.floor(position / GameConstants.TILE_SIZE);
    }

    private static float center(int tile) {
        return (tile + 0.5f) * GameConstants.TILE_SIZE;
    }
}
