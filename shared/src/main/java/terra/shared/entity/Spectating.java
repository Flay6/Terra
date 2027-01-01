package terra.shared.entity;

import java.util.Map;

/** Wem ein ausgeschiedener Spieler zuschaut. Server und Client wählen nach derselben Regel. */
public final class Spectating {
    private Spectating() {
    }

    /**
     * Nummer des beobachteten Spielers: der erste, der noch steht, sonst der erste am Boden.
     *
     * @return 0, wenn niemand mehr im Spiel ist
     */
    public static int target(Map<Integer, PlayerState> players) {
        int downed = 0;
        for (Map.Entry<Integer, PlayerState> entry : players.entrySet()) {
            if (!entry.getValue().isOut()) {
                return entry.getKey();
            }
            if (downed == 0 && entry.getValue().isDowned()) {
                downed = entry.getKey();
            }
        }
        return downed;
    }
}
