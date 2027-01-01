package terra.shared.world;

/** Art eines Knotens auf der Weltkarte. */
public enum NodeType {
    NORMAL,
    /** Mehr und zähere Gegner. */
    ELITE,
    /** Zusätzliche Schatzkammern. */
    TREASURE,
    MERCHANT,
    /** Jeder Knoten auf jedem 10. Level. */
    BOSS
}
