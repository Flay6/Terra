package terra.shared.entity;

/** Was eine Spielfigur gerade tut. Die Reihenfolge ist Teil des Netzwerkformats. */
public enum PlayerAction {
    NONE,
    ATTACK,
    SPECIAL,
    DODGE,
    /** Kampfunfähig, wartet auf Wiederbelebung. */
    DOWNED,
    /** Nicht rechtzeitig wiederbelebt, schaut bis zum Ende des Dungeons zu. */
    DEAD;

    public boolean isAttack() {
        return this == ATTACK || this == SPECIAL;
    }
}
