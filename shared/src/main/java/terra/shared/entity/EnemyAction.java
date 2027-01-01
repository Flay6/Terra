package terra.shared.entity;

/** Sichtbare Aktion eines Gegners. Die Reihenfolge ist Teil des Netzwerkformats. */
public enum EnemyAction {
    IDLE,
    WALK,
    /** Ankündigung eines Angriffs. */
    WINDUP,
    /** Angriff ausgeführt, kurz ungeschützt. */
    RECOVER,
    HURT
}
