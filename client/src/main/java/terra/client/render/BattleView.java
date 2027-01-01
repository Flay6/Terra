package terra.client.render;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.badlogic.gdx.graphics.Color;

import terra.client.net.GameClient;
import terra.client.net.GameClient.RemoteEnemy;
import terra.client.net.GameClient.RemotePlayer;
import terra.client.net.Prediction;
import terra.client.net.Shots;
import terra.shared.core.Angles;
import terra.shared.core.GameConstants;
import terra.shared.data.AttackConfig;
import terra.shared.data.EnemyConfig;
import terra.shared.data.GameData;
import terra.shared.entity.Direction;
import terra.shared.entity.EnemyAction;
import terra.shared.entity.EnemyState;
import terra.shared.entity.PlayerAction;
import terra.shared.entity.PlayerState;
import terra.shared.net.Message;
import terra.shared.world.TileType;

/**
 * Übersetzt den Spielstand in Bilder: Haltung der Figuren, Waffen, Hiebe, Ankündigungen und die Wirkung
 * von Treffern. Nichts davon beeinflusst das Spiel.
 */
public final class BattleView {
    /** Schadenszahl. {@code age} läuft von 0 bis 1. */
    public record Number(float x, float y, float age, float amount, Kind kind) {
    }

    public enum Kind {
        OWN,
        CRITICAL,
        /** Schaden eines Mitspielers. */
        ALLY,
        /** Eine Spielfigur wurde getroffen. */
        SUFFERED
    }

    /** Figur mit Beschriftung für die Anzeige über dem fertigen Bild. */
    public record Tag(int x, int y, String name, float health) {
    }

    private record FreshNumber(float x, float y, double born, float amount, Kind kind) {
    }

    private static final float FLASH_SECONDS = 0.13f;
    private static final float NUMBER_SECONDS = 0.85f;
    private static final float HURT_SECONDS = 0.35f;
    private static final float WALK_FRAME_SECONDS = 0.12f;
    private static final int SLASH_TICKS = 9;
    private static final int SPIN_TICKS = 16;
    /** Reichweite, für die das Bild des Hiebs gezeichnet ist. */
    private static final float SLASH_REACH = 39;
    /** Geschosse fliegen in Brusthöhe, gerechnet wird am Boden. */
    private static final int SHOT_HEIGHT = 10;
    private static final int WINDUP_COLUMN = 4;
    private static final int STRIKE_COLUMN = 5;
    private static final Color SLASH_LIGHT = new Color(1, 0.9f, 0.6f, 1);
    private static final Color ENEMY_SLASH = new Color(1, 0.45f, 0.35f, 1);
    private static final Color DUST = new Color(0.85f, 0.78f, 0.6f, 1);
    private static final Color MAGIC = new Color(0.45f, 0.95f, 1, 1);
    private static final Color BLOOD = new Color(0.9f, 0.2f, 0.2f, 1);

    private final GameData data;
    private final Bursts bursts = new Bursts();
    private final Map<Integer, Double> enemyFlash = new HashMap<>();
    private final Map<Integer, Double> playerFlash = new HashMap<>();
    private final List<FreshNumber> numbers = new ArrayList<>();
    private final List<Figure> figures = new ArrayList<>();
    private final List<Mark> marks = new ArrayList<>();
    private final List<Glow> glows = new ArrayList<>();
    private final List<Tag> enemyTags = new ArrayList<>();
    private final List<Tag> playerTags = new ArrayList<>();
    private double time;
    private float shake;
    private double hurtUntil;
    private PlayerAction lastAction = PlayerAction.NONE;

    public BattleView(GameData data) {
        this.data = data;
    }

    /** Baut alles für das nächste Bild auf. {@code ownX} und {@code ownY} sind die gerundete eigene Position. */
    public void update(GameClient client, float alpha, float delta, int ownX, int ownY) {
        time += delta;
        shake = Math.max(0, shake - shake * 9 * delta - delta);
        bursts.update(delta);
        figures.clear();
        marks.clear();
        glows.clear();
        enemyTags.clear();
        playerTags.clear();
        client.drainHits().forEach(hit -> show(hit, client));
        client.drainImpacts().forEach(this::show);
        for (RemoteEnemy enemy : client.enemies(alpha)) {
            add(enemy);
        }
        for (RemotePlayer other : client.others(alpha)) {
            PlayerState state = other.state();
            add(client, other.info(), state, Math.round(state.x()), Math.round(state.y()), 0);
        }
        if (client.self() != null) {
            Prediction own = client.prediction();
            add(client, client.self(), own.state(), ownX, ownY, alpha);
            if (own.state().action() == PlayerAction.DODGE && lastAction != PlayerAction.DODGE) {
                bursts.emit(ownX, ownY, DUST, 10, 50, 0.4f);
            }
            lastAction = own.state().action();
        }
        for (Shots.Shot shot : client.shots(alpha)) {
            add(shot);
        }
        numbers.removeIf(number -> time - number.born() > NUMBER_SECONDS);
    }

    /** Vergisst alles vom bisherigen Ort. */
    public void clear() {
        numbers.clear();
        enemyFlash.clear();
        playerFlash.clear();
        bursts.clear();
        shake = 0;
        hurtUntil = 0;
    }

    /** Funken, wo sich gerade ein Tor, eine Truhe oder eine Rune verändert hat. */
    public void showChange(Message.TileChanged changed) {
        boolean gate = changed.type() == TileType.PATH;
        bursts.emit((changed.x() + 0.5f) * GameConstants.TILE_SIZE, (changed.y() + 0.9f) * GameConstants.TILE_SIZE,
                gate ? DUST : MAGIC, 16, 70, 0.6f);
    }

    /** Funken über einem gerade ausgebauten Gebäude, Mitte des Bauplatzes in Pixeln. */
    public void showUpgrade(float x, float y) {
        bursts.emit(x, y, DUST, 40, 90, 0.9f);
        bursts.emit(x, y + GameConstants.TILE_SIZE, SLASH_LIGHT, 50, 130, 1.1f);
    }

    public List<Figure> figures() {
        return figures;
    }

    public List<Mark> marks() {
        return marks;
    }

    public List<Glow> glows() {
        return glows;
    }

    public Bursts bursts() {
        return bursts;
    }

    public List<Tag> playerTags() {
        return playerTags;
    }

    /** Nur angeschlagene Gegner. */
    public List<Tag> enemyTags() {
        return enemyTags;
    }

    public List<Number> numbers() {
        return numbers.stream().map(number -> new Number(number.x(), number.y(),
                (float) (time - number.born()) / NUMBER_SECONDS, number.amount(), number.kind())).toList();
    }

    /** Stärke der roten Warnung nach einem eigenen Treffer, 0 bis 1. */
    public float hurt() {
        return (float) Math.max(0, (hurtUntil - time) / HURT_SECONDS);
    }

    /** Verschiebung durch das Kamerawackeln in ganzen Pixeln. */
    public int shakeX() {
        return (int) Math.round(Math.sin(time * 71) * shake);
    }

    public int shakeY() {
        return (int) Math.round(Math.sin(time * 93 + 1) * shake);
    }

    private void show(Message.Hit hit, GameClient client) {
        int self = client.self() == null ? 0 : client.self().playerId();
        boolean own = hit.sourceId() == self;
        Kind kind = !hit.onEnemy() ? Kind.SUFFERED : !own ? Kind.ALLY : hit.critical() ? Kind.CRITICAL : Kind.OWN;
        // Mehrere Treffer zugleich sollen sich nicht genau überdecken.
        float offset = numbers.size() % 3 * 9 - 9;
        numbers.add(new FreshNumber(hit.x() + offset, hit.y(), time, hit.amount(), kind));
        if (hit.onEnemy()) {
            enemyFlash.put(hit.targetId(), time + FLASH_SECONDS);
            bursts.emit(hit.x(), hit.y() + SHOT_HEIGHT, SLASH_LIGHT, hit.critical() ? 14 : 7, 110, 0.3f);
            if (hit.lethal()) {
                bursts.emit(hit.x(), hit.y() + SHOT_HEIGHT, ENEMY_SLASH, 34, 130, 0.7f);
                enemyFlash.remove(hit.targetId());
            }
            if (own) {
                shake = Math.max(shake, hit.lethal() || hit.critical() ? 2.4f : 1.2f);
            }
        } else {
            playerFlash.put(hit.targetId(), time + FLASH_SECONDS);
            bursts.emit(hit.x(), hit.y() + SHOT_HEIGHT, BLOOD, 12, 90, 0.4f);
            if (hit.targetId() == self) {
                shake = Math.max(shake, 3.5f);
                hurtUntil = time + HURT_SECONDS;
            }
        }
    }

    private void show(Shots.Impact impact) {
        Color color = colorOf(impact.config().id());
        boolean blast = impact.config().blastRadius() > 0;
        bursts.emit(impact.x(), impact.y() + SHOT_HEIGHT, color, blast ? 60 : 8,
                blast ? impact.config().blastRadius() * 4.5f : 70, blast ? 0.55f : 0.3f);
        if (blast) {
            bursts.emit(impact.x(), impact.y() + SHOT_HEIGHT, Color.WHITE, 16, 90, 0.35f);
            shake = Math.max(shake, 2.4f);
        }
    }

    private void add(RemoteEnemy enemy) {
        EnemyState state = enemy.state();
        EnemyConfig config = data.enemies().get(state.type());
        boolean windup = state.action() == EnemyAction.WINDUP;
        float progress = windup ? Math.min(1, enemy.actionTicks() / config.windupTicks()) : 0;
        int column = switch (state.action()) {
            case IDLE, HURT -> 0;
            case WALK -> walkFrame(enemy.id());
            case WINDUP -> WINDUP_COLUMN;
            case RECOVER -> STRIKE_COLUMN;
        };
        int tremble = progress > 0.55f ? (int) (time * 40) % 2 : 0;
        int x = Math.round(state.x()) + tremble;
        int y = Math.round(state.y());
        float degrees = Angles.toDegrees(state.aim());
        figures.add(new Figure(x, y, SpriteSheet.named("enemy_" + config.id()), column,
                Angles.cos(state.aim()) < 0 ? 0 : 1, 0, flash(enemyFlash, enemy.id()), null));
        boolean melee = config.behavior() == EnemyConfig.Behavior.MELEE;
        if (windup) {
            marks.add(new Mark(state.x(), state.y(), degrees, melee ? config.reach() : config.attackRange(),
                    melee ? config.arc() : 0, progress));
        } else if (melee && state.action() == EnemyAction.RECOVER && enemy.actionTicks() < SLASH_TICKS) {
            addSlash(state.x(), state.y() + SHOT_HEIGHT, degrees, config.reach(), enemy.actionTicks(), ENEMY_SLASH);
        }
        if (state.healthPercent() < 100) {
            enemyTags.add(new Tag(x, y + Figure.HEIGHT, "", state.healthPercent() / 100f));
        }
    }

    private void add(GameClient client, Message.PlayerJoined info, PlayerState state, int x, int y, float alpha) {
        if (state.isDead()) {
            return;
        }
        SpriteSheet sheet = SpriteSheet.values()[SpriteSheet.PLAYER_1.ordinal() + info.slot()];
        float turn = 0;
        if (state.isDowned()) {
            turn = 90;
        } else if (state.action() == PlayerAction.DODGE) {
            float share = Math.min(1, (state.actionTick() + alpha) / data.player().dodge().ticks());
            turn = (Angles.cos(state.aim()) > 0 ? -360 : 360) * share;
        }
        int column = state.moving() && !state.isDowned() && turn == 0 ? walkFrame(0) : 0;
        figures.add(new Figure(x, state.isDowned() ? y - 5 : y, sheet, column, state.facing().ordinal(), turn,
                flash(playerFlash, info.playerId()), turn == 0 ? held(client, state, alpha) : null));
        addSwing(client, state, x, y, alpha);
        playerTags.add(new Tag(x, y + Figure.HEIGHT, info.name(), state.health() / client.stats().health()));
    }

    private Figure.Held held(GameClient client, PlayerState state, float alpha) {
        String id = data.weapons().get(state.weapon()).id();
        SpriteSheet sheet = SpriteSheet.named("weapon_" + id);
        AttackConfig attack = client.attackOf(state);
        if (attack == null) {
            float degrees = switch (state.facing()) {
                case RIGHT -> 35;
                case LEFT -> 145;
                case DOWN -> 205;
                case UP -> 25;
            };
            return new Figure.Held(sheet, degrees, sheet.frameWidth() / 2f, state.facing() != Direction.DOWN);
        }
        float degrees = Angles.toDegrees(state.aim());
        float ticks = state.actionTick() + alpha;
        if (attack.isMelee()) {
            // Weit ausholen und dann in wenigen Ticks über das Ziel hinweg durchziehen.
            float swing = Math.clamp((ticks - attack.windupTicks() + 2) / 6, 0, 1);
            degrees += attack.arc() >= 360 ? swing * 360 : 100 - swing * 200;
        }
        return new Figure.Held(sheet, degrees, sheet.frameWidth() / 2f + 2, Angles.sin(state.aim()) > 0.4f);
    }

    private void addSwing(GameClient client, PlayerState state, int x, int y, float alpha) {
        AttackConfig attack = client.attackOf(state);
        if (attack == null || !attack.isMelee()) {
            return;
        }
        float ticks = state.actionTick() + alpha - attack.windupTicks();
        float degrees = Angles.toDegrees(state.aim());
        if (attack.arc() < 360 && ticks >= 0 && ticks < SLASH_TICKS) {
            addSlash(x, y + SHOT_HEIGHT, degrees, attack.range(), ticks, Color.WHITE);
        } else if (attack.arc() >= 360 && ticks >= 0 && ticks < SPIN_TICKS) {
            float turn = ticks / SPIN_TICKS * 540;
            for (int i = 0; i < 2; i++) {
                glows.add(new Glow(SpriteSheet.SLASH, 1, x, y + SHOT_HEIGHT, degrees + turn + i * 180,
                        attack.range() / SLASH_REACH, Color.WHITE, SLASH_LIGHT, i == 0 ? 70 : 0));
            }
        }
    }

    private void addSlash(float x, float y, float degrees, float reach, float ticks, Color tint) {
        int column = (int) (ticks / SLASH_TICKS * SpriteSheet.SLASH.columns());
        glows.add(new Glow(SpriteSheet.SLASH, column, x, y, degrees, reach / SLASH_REACH, tint, SLASH_LIGHT, 60));
    }

    private void add(Shots.Shot shot) {
        SpriteSheet sheet = SpriteSheet.named("shot_" + shot.config().id());
        int column = (int) (shot.age() / 5) % sheet.columns();
        boolean plain = sheet == SpriteSheet.ARROW;
        glows.add(new Glow(sheet, column, shot.x(), shot.y() + SHOT_HEIGHT, Angles.toDegrees(shot.aim()), 1,
                Color.WHITE, colorOf(shot.config().id()), plain ? 0 : 30 + shot.config().radius() * 5));
    }

    private int walkFrame(int offset) {
        return (int) (time / WALK_FRAME_SECONDS + offset) % SpriteSheet.PLAYER_1.columns();
    }

    private float flash(Map<Integer, Double> until, int id) {
        Double end = until.get(id);
        if (end == null) {
            return 0;
        }
        if (end <= time) {
            until.remove(id);
            return 0;
        }
        return 0.85f;
    }

    private static Color colorOf(String projectile) {
        return switch (projectile) {
            case "spark" -> new Color(0.45f, 0.8f, 1, 1);
            case "fireball" -> new Color(1, 0.55f, 0.15f, 1);
            case "spore" -> new Color(1, 0.4f, 0.8f, 1);
            case "power_arrow" -> new Color(1, 0.85f, 0.4f, 1);
            default -> new Color(0.9f, 0.8f, 0.6f, 1);
        };
    }
}
