package terra.shared.entity;

/** Was eine Spielfigur gerade tut. Die Reihenfolge ist Teil des Netzwerkformats. */
public enum PlayerAction {
    NONE,
    ATTACK,
    SPECIAL,
    DODGE,
    /** Kampfunfähig, wartet auf Wiederbelebung. */
    DOWNED;

    public boolean isAttack() {
        return this == ATTACK || this == SPECIAL;
    }
}
