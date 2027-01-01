package terra.shared.entity;

import java.util.List;

import terra.shared.core.Angles;
import terra.shared.core.GameConstants;
import terra.shared.data.AttackConfig;
import terra.shared.data.GameData;
import terra.shared.data.PlayerConfig;
import terra.shared.data.WeaponConfig;
import terra.shared.world.Collision;
import terra.shared.world.TileMap;

/**
 * Regeln der Spielfigur für genau einen Tick: Laufen, Angriffsablauf, Ausweichrolle, Ausdauer und Mana.
 * Server und Client-Vorhersage benutzen dieselbe Klasse, deshalb liefern beide aus gleichen Eingaben das
 * gleiche Ergebnis. Treffer und Leben bestimmt allein der Server.
 */
public final class PlayerMovement {
    private static final float DIAGONAL = 0.70710677f;

    private final TileMap map;
    private final PlayerConfig config;
    private final List<WeaponConfig> weapons;

    public PlayerMovement(TileMap map, GameData data) {
        this.map = map;
        this.config = data.player();
        this.weapons = data.weapons();
    }

    public PlayerState step(PlayerState state, PlayerInput input) {
        if (state.isOut()) {
            return state;
        }
        PlayerState next = start(advance(regenerate(state)), input);
        return next.action() == PlayerAction.DODGE ? roll(next) : walk(next, input);
    }

    /** Laufender Angriff oder {@code null}. */
    public AttackConfig attackOf(PlayerState state) {
        return switch (state.action()) {
            case ATTACK -> weapons.get(state.weapon()).attack();
            case SPECIAL -> weapons.get(state.weapon()).special();
            case NONE, DODGE, DOWNED, DEAD -> null;
        };
    }

    /** Fällt der Schlag oder Schuss genau in diesem Tick? */
    public boolean isRelease(PlayerState state) {
        AttackConfig attack = attackOf(state);
        return attack != null && state.actionTick() == attack.windupTicks();
    }

    /** Schützt die Ausweichrolle gerade vor Treffern? */
    public boolean isProtected(PlayerState state) {
        return state.action() == PlayerAction.DODGE && state.actionTick() < config.dodge().protectedTicks();
    }

    private PlayerState regenerate(PlayerState state) {
        float stamina = state.stamina();
        if (state.action() == PlayerAction.NONE) {
            stamina = Math.min(config.stamina(), stamina + config.staminaPerSecond() * GameConstants.TICK_SECONDS);
        }
        float mana = Math.min(config.mana(), state.mana() + config.manaPerSecond() * GameConstants.TICK_SECONDS);
        return stamina == state.stamina() && mana == state.mana() ? state : state.withResources(stamina, mana);
    }

    private PlayerState advance(PlayerState state) {
        if (state.action() == PlayerAction.NONE) {
            return state;
        }
        AttackConfig attack = attackOf(state);
        int length = attack == null ? config.dodge().ticks() : attack.ticks();
        int tick = state.actionTick() + 1;
        return tick < length ? state.acting(state.action(), tick, state.aim())
                : state.acting(PlayerAction.NONE, 0, state.aim());
    }

    /** Beginnt neue Aktionen. Nach dem Treffer bricht eine Ausweichrolle den Rest des Angriffs ab. */
    private PlayerState start(PlayerState state, PlayerInput input) {
        AttackConfig running = attackOf(state);
        boolean free = state.action() == PlayerAction.NONE;
        boolean released = running != null && state.actionTick() > running.windupTicks();
        if (input.has(InputButtons.DODGE) && (free || released) && state.stamina() >= config.dodge().staminaCost()) {
            return state.withResources(state.stamina() - config.dodge().staminaCost(), state.mana())
                    .acting(PlayerAction.DODGE, 0, rollDirection(state, input));
        }
        if (running != null && !released) {
            // Bis zum Schuss lässt sich noch nachzielen.
            return state.acting(state.action(), state.actionTick(), input.aim());
        }
        if (!free) {
            return state;
        }
        PlayerState ready = input.weapon() == state.weapon() || input.weapon() >= weapons.size()
                ? state : state.holding(input.weapon());
        WeaponConfig weapon = weapons.get(ready.weapon());
        if (input.has(InputButtons.SPECIAL) && canPay(ready, weapon.special())) {
            return begin(ready, PlayerAction.SPECIAL, weapon.special(), input.aim());
        }
        if (input.has(InputButtons.ATTACK) && canPay(ready, weapon.attack())) {
            return begin(ready, PlayerAction.ATTACK, weapon.attack(), input.aim());
        }
        return ready;
    }

    private static boolean canPay(PlayerState state, AttackConfig attack) {
        return state.stamina() >= attack.staminaCost() && state.mana() >= attack.manaCost();
    }

    private static PlayerState begin(PlayerState state, PlayerAction action, AttackConfig attack, int aim) {
        return state.withResources(state.stamina() - attack.staminaCost(), state.mana() - attack.manaCost())
                .acting(action, 0, aim);
    }

    /** Ohne Bewegungstaste geht die Rolle in Blickrichtung. */
    private static int rollDirection(PlayerState state, PlayerInput input) {
        int directionX = axis(input.buttons(), InputButtons.RIGHT, InputButtons.LEFT);
        int directionY = axis(input.buttons(), InputButtons.UP, InputButtons.DOWN);
        if (directionX != 0 || directionY != 0) {
            return Angles.of(directionX, directionY);
        }
        return switch (state.facing()) {
            case RIGHT -> 0;
            case UP -> Angles.STEPS / 4;
            case LEFT -> Angles.STEPS / 2;
            case DOWN -> Angles.STEPS * 3 / 4;
        };
    }

    private PlayerState roll(PlayerState state) {
        float distance = config.dodge().speed() * GameConstants.TICK_SECONDS;
        return move(state, Angles.cos(state.aim()) * distance, Angles.sin(state.aim()) * distance,
                Direction.of(state.aim()));
    }

    private PlayerState walk(PlayerState state, PlayerInput input) {
        int directionX = axis(input.buttons(), InputButtons.RIGHT, InputButtons.LEFT);
        int directionY = axis(input.buttons(), InputButtons.UP, InputButtons.DOWN);
        float distance = config.speed() * GameConstants.TICK_SECONDS;
        if (directionX != 0 && directionY != 0) {
            distance *= DIAGONAL;
        }
        AttackConfig attack = attackOf(state);
        if (attack == null) {
            return move(state, directionX * distance, directionY * distance,
                    facing(state.facing(), directionX, directionY));
        }
        distance *= attack.moveFactor();
        float lunge = state.actionTick() <= attack.windupTicks() ? attack.lunge() * GameConstants.TICK_SECONDS : 0;
        return move(state, directionX * distance + Angles.cos(state.aim()) * lunge,
                directionY * distance + Angles.sin(state.aim()) * lunge, Direction.of(state.aim()));
    }

    private PlayerState move(PlayerState state, float dx, float dy, Direction facing) {
        float width = config.hitboxWidth();
        float height = config.hitboxHeight();
        float x = Collision.moveX(map, state.x(), state.y(), width, height, dx);
        float y = Collision.moveY(map, x, state.y(), width, height, dy);
        boolean moved = x != state.x() || y != state.y();
        return moved || state.moving() || facing != state.facing() ? state.movedTo(x, y, facing, moved) : state;
    }

    private static int axis(int buttons, int positive, int negative) {
        return ((buttons & positive) != 0 ? 1 : 0) - ((buttons & negative) != 0 ? 1 : 0);
    }

    /** Diagonal bleibt die bisherige Blickrichtung, solange sie zur Bewegung passt. */
    private static Direction facing(Direction current, int directionX, int directionY) {
        if (directionX == 0 && directionY == 0) {
            return current;
        }
        Direction horizontal = directionX > 0 ? Direction.RIGHT : Direction.LEFT;
        Direction vertical = directionY > 0 ? Direction.UP : Direction.DOWN;
        if (directionX == 0) {
            return vertical;
        }
        if (directionY == 0) {
            return horizontal;
        }
        return current == vertical ? vertical : horizontal;
    }
}
