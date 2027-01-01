package terra.shared.combat;

import terra.shared.core.Angles;

/** Trefferprüfung mit Kreisen. Alle Positionen sind Fußpunkte in Pixeln. */
public final class HitTest {
    private HitTest() {
    }

    public static boolean circles(float x1, float y1, float x2, float y2, float radii) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        return dx * dx + dy * dy <= radii * radii;
    }

    /** Trifft ein Kreisausschnitt von {@code x, y} in Richtung {@code aim} den Körper? */
    public static boolean sector(float x, float y, int aim, float range, float arc,
                                 float bodyX, float bodyY, float bodyRadius) {
        if (!circles(x, y, bodyX, bodyY, range + bodyRadius)) {
            return false;
        }
        double distance = Math.hypot(bodyX - x, bodyY - y);
        if (arc >= 360 || distance <= bodyRadius) {
            return true;
        }
        // Auch ein Körper, der den Rand des Ausschnitts nur streift, ist getroffen.
        double bodyAngle = Math.toDegrees(Math.asin(bodyRadius / distance));
        return Angles.degreesBetween(aim, Angles.of(bodyX - x, bodyY - y)) <= arc / 2 + bodyAngle;
    }
}
