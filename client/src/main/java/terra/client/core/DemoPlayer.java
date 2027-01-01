package terra.client.core;

import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;

import terra.client.net.GameClient;
import terra.client.net.GameClient.RemoteEnemy;
import terra.shared.core.Angles;
import terra.shared.core.GameConstants;
import terra.shared.core.SplitMix64;
import terra.shared.data.EnemyConfig;
import terra.shared.data.GameData;
import terra.shared.entity.EnemyAction;
import terra.shared.entity.InputButtons;
import terra.shared.entity.PlayerInput;
import terra.shared.entity.PlayerState;
import terra.shared.world.Pathfinder;
import terra.shared.world.Pathfinder.Tile;
import terra.shared.world.TileMap;

/**
 * Spielt selbstständig: sucht Gegner, kämpft abwechselnd mit allen Waffen und weicht aus. Für Messungen und
 * für Tests mit mehreren Clients, sendet wie ein Mensch nur Eingaben.
 */
public final class DemoPlayer {
    private static final int FIGHT_DISTANCE = 230;
    private static final int WEAPON_TICKS = 420;
    private static final int SPECIAL_TICKS = 150;
    private static final int REPATH_TICKS = 30;
    private static final int STEER_TOLERANCE = 2;

    private final GameClient client;
    private final GameData data;
    private final SplitMix64 random;
    private Pathfinder pathfinder;
    private Deque<Tile> path = new ArrayDeque<>();
    private int ticks;
    private int nextPathTick;

    public DemoPlayer(GameClient client, GameData data, long seed) {
        this.client = client;
        this.data = data;
        this.random = new SplitMix64(seed);
    }

    public PlayerInput next() {
        ticks++;
        if (client.status() != GameClient.Status.PLAYING) {
            return PlayerInput.NONE;
        }
        PlayerState self = client.prediction().state();
        int weapon = ticks / WEAPON_TICKS % data.weapons().size();
        RemoteEnemy enemy = client.enemies(0).stream().min(Comparator.comparingDouble(other -> distance(self, other)))
                .filter(other -> distance(self, other) < FIGHT_DISTANCE).orElse(null);
        if (enemy == null) {
            return new PlayerInput(wander(self), 0, weapon, 0);
        }
        return new PlayerInput(fight(self, enemy, weapon),
                Angles.of(enemy.state().x() - self.x(), enemy.state().y() - self.y()), weapon, 0);
    }

    private int fight(PlayerState self, RemoteEnemy enemy, int weapon) {
        EnemyConfig config = data.enemies().get(enemy.state().type());
        boolean melee = data.weapons().get(weapon).attack().isMelee();
        double distance = distance(self, enemy);
        boolean danger = enemy.state().action() == EnemyAction.WINDUP && distance < config.reach() + 12
                && enemy.actionTicks() > config.windupTicks() - 9;
        if (danger) {
            return steer(self, 2 * self.x() - enemy.state().x(), 2 * self.y() - enemy.state().y())
                    | InputButtons.DODGE;
        }
        int buttons = 0;
        if (distance > (melee ? 30 : 130)) {
            buttons |= follow(self, tile(enemy.state().x()), tile(enemy.state().y()));
        } else if (!melee && distance < 70) {
            buttons |= steer(self, 2 * self.x() - enemy.state().x(), 2 * self.y() - enemy.state().y());
        }
        if (distance < (melee ? 40 : 190)) {
            buttons |= ticks % SPECIAL_TICKS < 10 ? InputButtons.SPECIAL : InputButtons.ATTACK;
        }
        return buttons;
    }

    private int wander(PlayerState self) {
        if (path.isEmpty()) {
            TileMap map = client.map();
            search(self, random.nextInt(map.width()), random.nextInt(map.height()));
        }
        return followPath(self);
    }

    private int follow(PlayerState self, int tileX, int tileY) {
        if (ticks >= nextPathTick || path.isEmpty()) {
            search(self, tileX, tileY);
        }
        return followPath(self);
    }

    private void search(PlayerState self, int tileX, int tileY) {
        if (pathfinder == null) {
            pathfinder = new Pathfinder(client.map());
        }
        path = pathfinder.find(tile(self.x()), tile(self.y()), tileX, tileY, Integer.MAX_VALUE);
        nextPathTick = ticks + REPATH_TICKS;
    }

    private int followPath(PlayerState self) {
        while (!path.isEmpty() && steer(self, center(path.peek().x()), center(path.peek().y())) == 0) {
            path.remove();
        }
        return path.isEmpty() ? 0 : steer(self, center(path.peek().x()), center(path.peek().y()));
    }

    private static int steer(PlayerState self, float x, float y) {
        int buttons = 0;
        if (Math.abs(x - self.x()) > STEER_TOLERANCE) {
            buttons |= x > self.x() ? InputButtons.RIGHT : InputButtons.LEFT;
        }
        if (Math.abs(y - self.y()) > STEER_TOLERANCE) {
            buttons |= y > self.y() ? InputButtons.UP : InputButtons.DOWN;
        }
        return buttons;
    }

    private static double distance(PlayerState self, RemoteEnemy enemy) {
        return Math.hypot(enemy.state().x() - self.x(), enemy.state().y() - self.y());
    }

    private static int tile(float position) {
        return (int) Math.floor(position / GameConstants.TILE_SIZE);
    }

    private static float center(int tile) {
        return (tile + 0.5f) * GameConstants.TILE_SIZE;
    }
}
