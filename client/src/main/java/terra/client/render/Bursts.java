package terra.client.render;

import java.util.function.Consumer;

import com.badlogic.gdx.graphics.Color;

import terra.shared.core.SplitMix64;

/** Funken und Splitter nach Treffern. Alle Objekte entstehen einmal, die ältesten werden überschrieben. */
public final class Bursts {
    static final class Spark {
        float x;
        float y;
        float speedX;
        float speedY;
        float red;
        float green;
        float blue;
        int size;
        float left;
        float duration = 1;

        float opacity() {
            return Math.min(1, left / duration * 2);
        }
    }

    static final int CAPACITY = 320;
    private static final float DRAG = 3.2f;
    private static final float GRAVITY = 90;

    private final Spark[] sparks = new Spark[CAPACITY];
    private final SplitMix64 random = new SplitMix64(1);
    private int next;

    public Bursts() {
        for (int i = 0; i < CAPACITY; i++) {
            sparks[i] = new Spark();
        }
    }

    /** Streut Funken in alle Richtungen. */
    void emit(float x, float y, Color color, int count, float speed, float seconds) {
        for (int i = 0; i < count; i++) {
            Spark spark = sparks[next];
            next = (next + 1) % CAPACITY;
            double angle = random.nextDouble() * 2 * Math.PI;
            float power = speed * (0.35f + 0.65f * (float) random.nextDouble());
            float shade = 0.75f + 0.25f * (float) random.nextDouble();
            spark.x = x;
            spark.y = y;
            spark.speedX = (float) Math.cos(angle) * power;
            spark.speedY = (float) Math.sin(angle) * power + speed * 0.3f;
            spark.red = color.r * shade;
            spark.green = color.g * shade;
            spark.blue = color.b * shade;
            spark.size = 1 + random.nextInt(3);
            spark.duration = seconds * (0.6f + 0.4f * (float) random.nextDouble());
            spark.left = spark.duration;
        }
    }

    void update(float delta) {
        float drag = Math.max(0, 1 - DRAG * delta);
        for (Spark spark : sparks) {
            if (spark.left > 0) {
                spark.left -= delta;
                spark.x += spark.speedX * delta;
                spark.y += spark.speedY * delta;
                spark.speedX *= drag;
                spark.speedY = spark.speedY * drag - GRAVITY * delta;
            }
        }
    }

    void clear() {
        for (Spark spark : sparks) {
            spark.left = 0;
        }
    }

    void forEachActive(Consumer<Spark> action) {
        for (Spark spark : sparks) {
            if (spark.left > 0) {
                action.accept(spark);
            }
        }
    }
}
