package terra.client.ui;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;

import terra.client.net.GameClient;
import terra.client.net.GameClient.RemotePlayer;
import terra.client.render.BattleView;
import terra.client.render.PixelViewport;
import terra.shared.core.GameConstants;
import terra.shared.core.ShortNumber;
import terra.shared.data.GameData;
import terra.shared.data.PlayerConfig;
import terra.shared.entity.PlayerState;

/** Anzeigen im Kampf: eigene Werte, Lebensbalken, Gruppe, Schadenszahlen und Hinweise zur Wiederbelebung. */
public final class Hud {
    private static final Color BACK = new Color(0.03f, 0.06f, 0.08f, 0.85f);
    private static final Color HEALTH = new Color(0.87f, 0.22f, 0.2f, 1);
    private static final Color STAMINA = new Color(0.95f, 0.76f, 0.25f, 1);
    private static final Color MANA = new Color(0.28f, 0.56f, 0.95f, 1);
    private static final Color ALLY = new Color(0.38f, 0.82f, 0.38f, 1);
    private static final Color HURT = new Color(0.8f, 0.05f, 0.05f, 1);
    private static final Color CRITICAL = new Color(1, 0.75f, 0.2f, 1);
    private static final Color ALLY_DAMAGE = new Color(0.75f, 0.8f, 0.85f, 1);
    private static final Color SUFFERED = new Color(1, 0.35f, 0.3f, 1);
    private static final int LEFT = 8;
    private static final int BOTTOM = 8;
    private static final int BAR_WIDTH = 132;
    private static final int ENEMY_BAR_WIDTH = 24;
    private static final int PARTY_BAR_WIDTH = 90;
    private static final int PARTY_SPACING = 26;
    private static final int NUMBER_RISE = 26;

    private final GameData data;
    private final PlayerConfig config;
    private final Color fade = new Color();

    public Hud(GameData data) {
        this.data = data;
        this.config = data.player();
    }

    /** Anzeigen an Figuren, in Weltkoordinaten. */
    public void drawWorld(Overlay overlay, Batch batch, BattleView view) {
        List<BattleView.Tag> players = view.playerTags();
        if (players.size() > 1) {
            for (BattleView.Tag tag : players) {
                overlay.drawName(batch, tag.name(), tag.x(), tag.y() + 4);
                bar(overlay, batch, tag.x() - ENEMY_BAR_WIDTH / 2, tag.y() + 1, ENEMY_BAR_WIDTH, 3, tag.health(), ALLY);
            }
        }
        for (BattleView.Tag tag : view.enemyTags()) {
            bar(overlay, batch, tag.x() - ENEMY_BAR_WIDTH / 2, tag.y() + 3, ENEMY_BAR_WIDTH, 3, tag.health(), HEALTH);
        }
        for (BattleView.Number number : view.numbers()) {
            fade.set(colorOf(number.kind()));
            fade.a = Math.min(1, (1 - number.age()) * 2.5f);
            float rise = 1 - (1 - number.age()) * (1 - number.age());
            String text = ShortNumber.format(number.amount()) + (number.kind() == BattleView.Kind.CRITICAL ? "!" : "");
            overlay.drawNumber(batch, text, Math.round(number.x()),
                    Math.round(number.y() + PixelViewport.HEIGHT / 10f + rise * NUMBER_RISE), fade);
        }
    }

    /** Feste Anzeigen am Bildrand. */
    public void draw(Overlay overlay, Batch batch, Texts texts, GameClient client, BattleView view) {
        PlayerState self = client.prediction().state();
        float hurt = view.hurt();
        if (hurt > 0) {
            fade.set(HURT);
            fade.a = 0.55f * hurt;
            overlay.drawFrame(batch, 10, fade);
        }
        bar(overlay, batch, LEFT, BOTTOM + 16, BAR_WIDTH, 9, self.health() / client.stats().health(), HEALTH);
        bar(overlay, batch, LEFT, BOTTOM + 8, BAR_WIDTH, 5, self.stamina() / config.stamina(), STAMINA);
        bar(overlay, batch, LEFT, BOTTOM, BAR_WIDTH, 5, self.mana() / config.mana(), MANA);
        overlay.drawText(batch, ShortNumber.format(Math.ceil(self.health())) + " / "
                + ShortNumber.format(client.stats().health()), LEFT + BAR_WIDTH + 8, BOTTOM + 27, Color.WHITE);
        overlay.drawText(batch, texts.get("hud.weapon",
                texts.get("weapon." + data.weapons().get(self.weapon()).id())), LEFT, BOTTOM + 44, Color.WHITE);
        drawParty(overlay, batch, client);
        drawDowned(overlay, batch, texts, client, self);
    }

    /** Platz, den die Balken der Mitspieler oben rechts einnehmen. */
    static int partyHeight(GameClient client) {
        return Math.max(0, client.playerCount() - 1) * PARTY_SPACING;
    }

    private void drawParty(Overlay overlay, Batch batch, GameClient client) {
        int top = PixelViewport.HEIGHT - 6;
        int left = PixelViewport.WIDTH - PARTY_BAR_WIDTH - LEFT;
        for (RemotePlayer other : client.others(0)) {
            overlay.drawText(batch, other.info().name(), left, top, Color.WHITE);
            bar(overlay, batch, left, top - 19, PARTY_BAR_WIDTH, 4, other.state().health() / client.stats().health(), ALLY);
            top -= PARTY_SPACING;
        }
    }

    private void drawDowned(Overlay overlay, Batch batch, Texts texts, GameClient client, PlayerState self) {
        List<RemotePlayer> others = client.others(0);
        List<String> lines = new ArrayList<>();
        int revival = 0;
        String dungeon = client.dungeon() == null ? "" : "_dungeon";
        if (self.isOut()) {
            if (others.stream().allMatch(other -> other.state().isOut())) {
                lines.add(texts.get(others.isEmpty() ? "down.alone" : "down.group"));
                lines.add(texts.get("down.return" + dungeon));
            } else if (self.isDead()) {
                RemotePlayer watched = client.watched(0);
                lines.add(texts.get("down.spectator", watched == null ? "" : watched.info().name()));
            } else {
                lines.add(texts.get("down.self"));
                lines.add(texts.get("down.wait" + dungeon, secondsLeft(self)));
                revival = self.revival();
            }
        } else {
            for (RemotePlayer other : others) {
                PlayerState state = other.state();
                if (state.isDowned()) {
                    boolean near = Math.hypot(state.x() - self.x(), state.y() - self.y())
                            <= config.recovery().reviveRange();
                    lines.add(texts.get(near ? "down.help" : "down.other", other.info().name(), secondsLeft(state)));
                    revival = near ? Math.max(revival, state.revival()) : revival;
                }
            }
        }
        if (!lines.isEmpty()) {
            overlay.drawLower(batch, lines.toArray(String[]::new));
        }
        if (revival > 0) {
            bar(overlay, batch, (PixelViewport.WIDTH - BAR_WIDTH) / 2, 62, BAR_WIDTH, 6, revival / 100f, ALLY);
        }
    }

    private int secondsLeft(PlayerState downed) {
        return Math.max(0, (int) Math.ceil(config.recovery().downSeconds()
                - (float) downed.actionTick() / GameConstants.TICKS_PER_SECOND));
    }

    private static void bar(Overlay overlay, Batch batch, int x, int y, int width, int height, float share,
                            Color color) {
        overlay.fill(batch, x - 1, y - 1, width + 2, height + 2, BACK);
        overlay.fill(batch, x, y, (int) Math.ceil(Math.clamp(share, 0, 1) * width), height, color);
    }

    private static Color colorOf(BattleView.Kind kind) {
        return switch (kind) {
            case OWN -> Color.WHITE;
            case CRITICAL -> CRITICAL;
            case ALLY -> ALLY_DAMAGE;
            case SUFFERED -> SUFFERED;
        };
    }
}
