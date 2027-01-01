package terra.server.combat;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import terra.server.entity.Enemy;
import terra.server.entity.EnemyWorld;
import terra.server.entity.ServerPlayer;
import terra.server.net.Interest;
import terra.shared.combat.Balancing;
import terra.shared.combat.HitTest;
import terra.shared.core.Angles;
import terra.shared.core.GameConstants;
import terra.shared.core.SplitMix64;
import terra.shared.data.AttackConfig;
import terra.shared.data.EnemyConfig;
import terra.shared.data.GameData;
import terra.shared.data.PlayerConfig;
import terra.shared.data.ProjectileConfig;
import terra.shared.entity.EnemyState;
import terra.shared.entity.PlayerMovement;
import terra.shared.entity.PlayerState;
import terra.shared.entity.ProjectileState;
import terra.shared.net.Message;
import terra.shared.net.MessageCodec;
import terra.shared.world.Pathfinder;
import terra.shared.world.TileMap;

/** Gegner, Geschosse, Treffer und Schaden. Alles hier entscheidet allein der Server. */
public final class Battle implements EnemyWorld {
    /**
     * Höchstens 400 ms zurück gelten Treffer auf das, was der Spieler gesehen hat. Bei 150 ms Ping liegen
     * mit Interpolation und Eingabepuffer 20 bis 24 Ticks zwischen Bild und Treffer.
     */
    static final int MAX_REWIND_TICKS = 24;
    private static final long STREAM_CAMPS = 20;
    private static final long STREAM_FIGHT = 21;
    /** Level der Gegner außerhalb der Dungeons. */
    private static final int OUTSIDE_LEVEL = 1;

    private final TileMap map;
    private final GameData data;
    private final PlayerMovement movement;
    private final Balancing balancing;
    private final Pathfinder pathfinder;
    private final SplitMix64 random;
    private final int level;
    /** Im Dungeon kehrt niemand an den Startpunkt zurück, sondern schaut zu. */
    private final boolean dungeon;
    private final List<Camp> camps;
    private final List<EnemyGroup> groups = new ArrayList<>();
    private final List<Enemy> enemies = new ArrayList<>();
    private final List<Projectile> projectiles = new ArrayList<>();
    private final ArrayDeque<Projectile> unusedProjectiles = new ArrayDeque<>();
    private final List<Message.Hit> hits = new ArrayList<>();
    /** Stellen in Pixeln, an denen seit dem letzten Abruf Gegner gefallen sind. Nur im Dungeon gibt es dafür Beute. */
    private final List<float[]> fallen = new ArrayList<>();
    private List<ServerPlayer> players = List.of();
    private int tick;
    private int nextEnemyId = 1;
    private int nextProjectileId = 1;
    private int scaledForPlayers = 1;
    private int defeatTicks;
    private boolean defeated;
    private int kills;

    /** Kampf auf der Landschaft mit Lagern, die immer wieder nachwachsen. */
    public Battle(TileMap map, GameData data, PlayerMovement movement, long seed) {
        this(map, data, movement, seed, OUTSIDE_LEVEL, false,
                Camp.place(map, data.balancing().camps(), SplitMix64.stream(seed, STREAM_CAMPS)));
    }

    /** Kampf im Dungeon. Die Gegner kommen mit {@link #addGroup} dazu. */
    public static Battle inDungeon(TileMap map, GameData data, PlayerMovement movement, long seed, int level) {
        return new Battle(map, data, movement, seed, level, true, List.of());
    }

    private Battle(TileMap map, GameData data, PlayerMovement movement, long seed, int level, boolean dungeon,
                   List<Camp> camps) {
        this.map = map;
        this.data = data;
        this.movement = movement;
        this.balancing = new Balancing(data);
        this.pathfinder = new Pathfinder(map);
        this.random = SplitMix64.stream(seed, STREAM_FIGHT);
        this.level = level;
        this.dungeon = dungeon;
        this.camps = camps;
        this.groups.addAll(camps);
    }

    /** Vor den Eingaben der Spieler aufrufen. */
    public void begin(int newTick, List<ServerPlayer> newPlayers) {
        tick = newTick;
        players = newPlayers;
        rescaleEnemies();
    }

    /** Angriff eines Spielers. Nahkampf trifft sofort, sonst startet ein Geschoss. */
    public void release(ServerPlayer player, Message.Input input) {
        PlayerState state = player.state();
        AttackConfig attack = movement.attackOf(state);
        int lag = Math.clamp(tick - input.keys().viewTick(), 0, MAX_REWIND_TICKS);
        double damage = player.stats().attack() * attack.damage();
        if (!attack.isMelee()) {
            launch(data.projectileIndex(attack.projectile()), state.x(), state.y(), state.aim(), player.slot(),
                    input.sequence(), player, attack, damage, lag);
            return;
        }
        for (Enemy enemy : List.copyOf(enemies)) {
            float x = enemy.xAt(tick - lag);
            float y = enemy.yAt(tick - lag);
            if (HitTest.sector(state.x(), state.y(), state.aim(), attack.range(), attack.arc(), x, y,
                    enemy.config().bodyRadius())) {
                int away = x == state.x() && y == state.y() ? state.aim() : Angles.of(x - state.x(), y - state.y());
                hitEnemy(enemy, player, damage, attack, away);
            }
        }
    }

    /** Nach den Eingaben der Spieler aufrufen. */
    public void tick() {
        moveProjectiles();
        for (Enemy enemy : enemies) {
            enemy.tick(this);
        }
        separateEnemies();
        enemies.forEach(enemy -> enemy.finishTick(tick));
        tickPlayers();
        spawnEnemies();
    }

    /** Treffer seit dem letzten Aufruf. */
    public List<Message.Hit> drainHits() {
        List<Message.Hit> result = List.copyOf(hits);
        hits.clear();
        return result;
    }

    /** Stellen, an denen seit dem letzten Aufruf Gegner gefallen sind. */
    public List<float[]> drainFallen() {
        List<float[]> result = List.copyOf(fallen);
        fallen.clear();
        return result;
    }

    public Map<Integer, EnemyState> visibleEnemies(PlayerState viewer, Interest interest) {
        List<Enemy> visible = enemies.stream().filter(enemy -> interest.contains(enemy.x(), enemy.y())).toList();
        Map<Integer, EnemyState> result = new HashMap<>();
        Interest.nearest(visible, MessageCodec.MAX_ENEMIES, enemy -> distance(viewer, enemy.x(), enemy.y()))
                .forEach(enemy -> result.put(enemy.id(), enemy.state()));
        return result;
    }

    public Map<Integer, ProjectileState> visibleProjectiles(PlayerState viewer, Interest interest) {
        List<Projectile> visible = projectiles.stream()
                .filter(projectile -> interest.contains(projectile.x(), projectile.y())).toList();
        Map<Integer, ProjectileState> result = new HashMap<>();
        Interest.nearest(visible, MessageCodec.MAX_PROJECTILES,
                        projectile -> distance(viewer, projectile.x(), projectile.y()))
                .forEach(projectile -> result.put(projectile.id(), projectile.state()));
        return result;
    }

    /** Stellt eine Gruppe auf, abwechselnd aus allen Gegnertypen. */
    public EnemyGroup addGroup(List<float[]> points, double toughness) {
        EnemyGroup group = new EnemyGroup();
        for (int i = 0; i < points.size(); i++) {
            group.enemies().add(spawn(i % data.enemies().size(), points.get(i)[0], points.get(i)[1], toughness));
        }
        groups.add(group);
        return group;
    }

    /** Liegt die ganze Gruppe lange genug am Boden? Nur im Dungeon, sonst geht es am Startpunkt weiter. */
    public boolean isDefeated() {
        return defeated;
    }

    /** Alle bisher besiegten Gegner. */
    public int kills() {
        return kills;
    }

    /** Schaden durch eine Falle. {@code base} gilt für Level 0. */
    public void trap(ServerPlayer player, double base) {
        hitPlayer(player, balancing.enemyDamage(base, level));
    }

    /** Liegt ein Mitspieler so nah, dass die Taste zum Benutzen ihm hilft? */
    public boolean canHelp(ServerPlayer helper) {
        return players.stream().anyMatch(other -> other != helper && other.state().isDowned()
                && isInReviveRange(other, helper));
    }

    Collection<Enemy> enemies() {
        return enemies;
    }

    /** Setzt einen Gegner ohne Lager ein. */
    Enemy spawn(int type, float x, float y) {
        return spawn(type, x, y, 1);
    }

    private Enemy spawn(int type, float x, float y, double toughness) {
        EnemyConfig config = data.enemies().get(type);
        Enemy enemy = new Enemy(nextEnemyId++, type, config, toughness, maxHealth(config, toughness),
                balancing.enemyDamage(config.damage(), level), x, y, tick);
        enemies.add(enemy);
        return enemy;
    }

    @Override
    public int currentTick() {
        return tick;
    }

    @Override
    public TileMap map() {
        return map;
    }

    @Override
    public Pathfinder pathfinder() {
        return pathfinder;
    }

    @Override
    public SplitMix64 random() {
        return random;
    }

    @Override
    public List<ServerPlayer> players() {
        return players;
    }

    @Override
    public void strike(Enemy enemy) {
        EnemyConfig config = enemy.config();
        for (ServerPlayer player : players) {
            PlayerState state = player.state();
            if (HitTest.sector(enemy.x(), enemy.y(), enemy.aim(), config.reach(), config.arc(),
                    state.x(), state.y(), data.player().bodyRadius())) {
                hitPlayer(player, enemy.damage());
            }
        }
    }

    @Override
    public void shoot(Enemy enemy) {
        launch(data.projectileIndex(enemy.config().projectile()), enemy.x(), enemy.y(), enemy.aim(),
                ProjectileState.ENEMY, 0, null, null, enemy.damage(), 0);
    }

    private void launch(int type, float x, float y, int aim, int owner, int sequence, ServerPlayer shooter,
                        AttackConfig attack, double damage, int lag) {
        Projectile projectile = unusedProjectiles.isEmpty() ? new Projectile() : unusedProjectiles.remove();
        ProjectileState state = new ProjectileState(type, MessageCodec.roundPosition(x), MessageCodec.roundPosition(y),
                aim, tick, owner, sequence);
        projectile.launch(nextProjectileId++, data.projectiles().get(type), state, shooter, attack, damage, lag);
        projectiles.add(projectile);
    }

    private void moveProjectiles() {
        projectiles.removeIf(projectile -> {
            // Im Tick des Schusses steht das Geschoss noch beim Schützen.
            if (projectile.state().spawnTick() == tick) {
                return false;
            }
            boolean flying = projectile.advance() && !map.blocksShotAt(projectile.x(), projectile.y());
            boolean stopped = projectile.state().isHostile() ? hitsPlayer(projectile) : hitsEnemy(projectile);
            if (flying && !stopped) {
                return false;
            }
            if (projectile.config().blastRadius() > 0) {
                explode(projectile);
            }
            unusedProjectiles.add(projectile);
            return true;
        });
    }

    /** Meldet, ob der Aufprall das Geschoss aufhält. */
    private boolean hitsEnemy(Projectile projectile) {
        ProjectileConfig config = projectile.config();
        for (Enemy enemy : List.copyOf(enemies)) {
            if (!HitTest.circles(projectile.x(), projectile.y(), enemy.xAt(tick - projectile.lag()),
                    enemy.yAt(tick - projectile.lag()), config.radius() + enemy.config().bodyRadius())) {
                continue;
            }
            if (config.blastRadius() > 0) {
                return true;
            }
            if (projectile.markHit(enemy.id())) {
                hitEnemy(enemy, projectile.shooter(), projectile.damage(), projectile.attack(),
                        projectile.state().aim());
                if (!config.pierces()) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean hitsPlayer(Projectile projectile) {
        for (ServerPlayer player : players) {
            PlayerState state = player.state();
            if (HitTest.circles(projectile.x(), projectile.y(), state.x(), state.y(),
                    projectile.config().radius() + data.player().bodyRadius())
                    && hitPlayer(player, projectile.damage())) {
                return true;
            }
        }
        return false;
    }

    private void explode(Projectile projectile) {
        float x = projectile.x();
        float y = projectile.y();
        for (Enemy enemy : List.copyOf(enemies)) {
            float enemyX = enemy.xAt(tick - projectile.lag());
            float enemyY = enemy.yAt(tick - projectile.lag());
            if (HitTest.circles(x, y, enemyX, enemyY,
                    projectile.config().blastRadius() + enemy.config().bodyRadius())) {
                hitEnemy(enemy, projectile.shooter(), projectile.damage(), projectile.attack(),
                        Angles.of(enemyX - x, enemyY - y));
            }
        }
    }

    private void hitEnemy(Enemy enemy, ServerPlayer player, double attackDamage, AttackConfig attack, int direction) {
        PlayerConfig config = data.player();
        boolean critical = random.nextDouble() < config.critChance();
        double damage = balancing.damage(attackDamage, enemy.config().defense(),
                critical ? config.critFactor() : 1, random.nextDouble());
        enemy.hurt(player.id(), damage, direction, attack.knockback(), attack.interrupts());
        hits.add(new Message.Hit(true, enemy.id(), player.id(), enemy.x(), enemy.y(), (float) damage, critical,
                enemy.isDead()));
        for (EnemyGroup group : groups) {
            if (group.enemies().contains(enemy)) {
                group.enemies().forEach(mate -> mate.alert(player.id(), 0));
                if (enemy.isDead()) {
                    group.remove(enemy, tick, GameConstants.ticks(data.balancing().campRespawnSeconds()));
                }
                break;
            }
        }
        if (enemy.isDead()) {
            enemies.remove(enemy);
            kills++;
            if (dungeon) {
                fallen.add(new float[] {enemy.x(), enemy.y()});
            }
        }
    }

    /** Meldet, ob der Spieler überhaupt getroffen werden konnte. */
    private boolean hitPlayer(ServerPlayer player, double attackDamage) {
        PlayerState state = player.state();
        if (state.isOut() || movement.isProtected(state) || player.isProtected(tick)) {
            return false;
        }
        double damage = balancing.damage(attackDamage, player.stats().defense(), 1, random.nextDouble());
        boolean downed = player.hurt(damage, tick,
                GameConstants.ticks(data.player().recovery().hurtProtectionSeconds()));
        hits.add(new Message.Hit(false, player.id(), 0, state.x(), state.y(), (float) damage, false, downed));
        return true;
    }

    /** Schiebt Gegner auseinander, damit eine Gruppe nicht zu einem einzigen verschmilzt. */
    private void separateEnemies() {
        for (int i = 0; i < enemies.size(); i++) {
            Enemy a = enemies.get(i);
            for (int j = i + 1; j < enemies.size(); j++) {
                Enemy b = enemies.get(j);
                float wanted = a.config().bodyRadius() + b.config().bodyRadius();
                if (!HitTest.circles(a.x(), a.y(), b.x(), b.y(), wanted)) {
                    continue;
                }
                int direction = a.x() == b.x() && a.y() == b.y() ? random.nextInt(Angles.STEPS)
                        : Angles.of(b.x() - a.x(), b.y() - a.y());
                float push = Math.min(1, (wanted - (float) Math.hypot(b.x() - a.x(), b.y() - a.y())) / 2);
                a.shift(map, -Angles.cos(direction) * push, -Angles.sin(direction) * push);
                b.shift(map, Angles.cos(direction) * push, Angles.sin(direction) * push);
            }
        }
    }

    private void tickPlayers() {
        PlayerConfig config = data.player();
        boolean allOut = !players.isEmpty() && players.stream().allMatch(player -> player.state().isOut());
        defeatTicks = allOut ? defeatTicks + 1 : 0;
        if (defeatTicks > GameConstants.ticks(config.recovery().defeatSeconds())) {
            if (dungeon) {
                defeated = true;
            } else {
                players.forEach(player -> player.respawn(tick));
                defeatTicks = 0;
            }
            return;
        }
        for (ServerPlayer player : players) {
            player.healSlowly(tick, config);
            if (player.state().isDowned() && player.tickDown(isHelped(player), tick, config)) {
                if (dungeon) {
                    player.die();
                } else {
                    player.respawn(tick);
                }
            }
        }
    }

    private boolean isHelped(ServerPlayer downed) {
        return players.stream().anyMatch(other -> other != downed && other.isInteracting()
                && isInReviveRange(downed, other));
    }

    private boolean isInReviveRange(ServerPlayer downed, ServerPlayer helper) {
        return HitTest.circles(downed.state().x(), downed.state().y(), helper.state().x(), helper.state().y(),
                data.player().recovery().reviveRange());
    }

    private void spawnEnemies() {
        if (players.isEmpty()) {
            return;
        }
        for (Camp camp : camps) {
            if (camp.isReady(tick) && players.stream()
                    .noneMatch(player -> new Interest(player.state(), map).contains(camp.x(), camp.y()))) {
                List<float[]> points = camp.spawnPoints(map, balancing.campSize(players.size()), random);
                for (int i = 0; i < points.size(); i++) {
                    camp.enemies().add(spawn(i % data.enemies().size(), points.get(i)[0], points.get(i)[1]));
                }
            }
        }
    }

    private void rescaleEnemies() {
        int count = Math.max(1, players.size());
        if (count != scaledForPlayers) {
            scaledForPlayers = count;
            enemies.forEach(enemy -> enemy.rescale(maxHealth(enemy.config(), enemy.toughness())));
        }
    }

    private double maxHealth(EnemyConfig config, double toughness) {
        return toughness * balancing.enemyHealth(config.health(), level, scaledForPlayers);
    }

    private static double distance(PlayerState viewer, float x, float y) {
        return Math.hypot(viewer.x() - x, viewer.y() - y);
    }
}
