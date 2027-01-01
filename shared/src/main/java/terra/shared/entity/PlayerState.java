package terra.shared.entity;

import terra.shared.data.PlayerConfig;

/**
 * Zustand einer Spielfigur. x und y sind die Mitte der Füße in Pixeln.
 *
 * @param actionTick Ticks seit Beginn der Aktion
 * @param aim        Richtung des Angriffs oder der Ausweichrolle
 * @param revival    Fortschritt der Wiederbelebung in Prozent
 */
public record PlayerState(float x, float y, Direction facing, boolean moving, PlayerAction action, int actionTick,
                          int aim, int weapon, float health, float stamina, float mana, int revival)
        implements Interpolated<PlayerState> {
    /** Unverletzte Figur, die nach vorn schaut. */
    public static PlayerState spawn(float x, float y, PlayerConfig config) {
        return new PlayerState(x, y, Direction.DOWN, false, PlayerAction.NONE, 0, 0, 0,
                config.health(), config.stamina(), config.mana(), 0);
    }

    public boolean isDowned() {
        return action == PlayerAction.DOWNED;
    }

    public boolean isDead() {
        return action == PlayerAction.DEAD;
    }

    /** Kann gerade weder handeln noch getroffen werden. */
    public boolean isOut() {
        return isDowned() || isDead();
    }

    public PlayerState movedTo(float newX, float newY, Direction newFacing, boolean newMoving) {
        return new PlayerState(newX, newY, newFacing, newMoving, action, actionTick, aim, weapon,
                health, stamina, mana, revival);
    }

    public PlayerState acting(PlayerAction newAction, int newTick, int newAim) {
        return new PlayerState(x, y, facing, moving, newAction, newTick, newAim, weapon,
                health, stamina, mana, revival);
    }

    public PlayerState holding(int newWeapon) {
        return new PlayerState(x, y, facing, moving, action, actionTick, aim, newWeapon,
                health, stamina, mana, revival);
    }

    public PlayerState withHealth(float newHealth) {
        return new PlayerState(x, y, facing, moving, action, actionTick, aim, weapon,
                newHealth, stamina, mana, revival);
    }

    public PlayerState withResources(float newStamina, float newMana) {
        return new PlayerState(x, y, facing, moving, action, actionTick, aim, weapon,
                health, newStamina, newMana, revival);
    }

    public PlayerState withRevival(int newRevival) {
        return new PlayerState(x, y, facing, moving, action, actionTick, aim, weapon,
                health, stamina, mana, newRevival);
    }

    @Override
    public PlayerState towards(PlayerState next, float share) {
        return next.movedTo(Interpolated.mix(x, next.x, share), Interpolated.mix(y, next.y, share),
                next.facing, next.moving);
    }
}
