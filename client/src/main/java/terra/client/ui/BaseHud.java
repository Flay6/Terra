package terra.client.ui;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;

import terra.client.net.GameClient;
import terra.client.render.MapArt;
import terra.client.render.PixelViewport;
import terra.shared.base.BaseState;
import terra.shared.base.BuildingType;
import terra.shared.base.Resource;
import terra.shared.base.Resources;
import terra.shared.core.ShortNumber;
import terra.shared.net.Message;

/** Anzeigen zu Gold, Rohstoffen, Ausbau und Speichern. */
public final class BaseHud {
    /** Aufsteigende Zeile an der Stelle, an der es Beute gab. */
    private record Floating(float x, float y, String text, Color color, double born) {
    }

    private static final int WIDTH = 92;
    private static final int LEFT = PixelViewport.WIDTH - WIDTH - 6;
    private static final int LINE = 15;
    private static final int NOTICE_TOP = PixelViewport.HEIGHT - 62;
    private static final double FLOAT_SECONDS = 1.6;
    private static final double SAVED_SECONDS = 2;
    private static final double NOTICE_SECONDS = 5;
    private static final Color WOOD = new Color(0.9f, 0.72f, 0.46f, 1);
    private static final Color FULL = new Color(1, 0.72f, 0.35f, 1);

    private final MapArt art;
    private final Texts texts;
    private final List<Floating> floating = new ArrayList<>();
    private final Color fade = new Color();
    private double time;
    private BaseState shown;
    private String notice = "";
    private double noticeEnd;
    private double savedEnd;
    private boolean saveFailed;

    public BaseHud(MapArt art, Texts texts) {
        this.art = art;
        this.texts = texts;
    }

    /** Übernimmt Beute, Ausbau und Speichern seit dem letzten Bild und liefert gerade ausgebaute Gebäude. */
    public List<BuildingType> update(GameClient client, float delta) {
        time += delta;
        floating.removeIf(line -> time - line.born() > FLOAT_SECONDS);
        client.drainLoot().forEach(this::show);
        Boolean saved = client.pollSaved();
        if (saved != null) {
            saveFailed = !saved;
            savedEnd = time + SAVED_SECONDS;
        }
        List<BuildingType> upgraded = new ArrayList<>();
        BaseState base = client.base();
        if (shown != null && !shown.levels().equals(base.levels())) {
            for (BuildingType type : BuildingType.values()) {
                if (base.level(type) > shown.level(type)) {
                    upgraded.add(type);
                    notice = texts.get(base.level(type) == 1 ? "base.built" : "base.upgraded",
                            BaseTexts.name(texts, type), base.level(type));
                    noticeEnd = time + NOTICE_SECONDS;
                }
            }
        }
        shown = base;
        return upgraded;
    }

    private void show(Message.Loot loot) {
        int line = 0;
        for (Resource resource : Resource.values()) {
            long amount = loot.resources().get(resource);
            if (amount > 0) {
                add(loot, line++, amount, texts.get("resource." + resource.id()), WOOD);
            }
        }
        if (loot.gold() > 0) {
            add(loot, line, loot.gold(), texts.get("resource.gold"), Color.GOLD);
        }
    }

    private void add(Message.Loot loot, int line, long amount, String name, Color color) {
        floating.add(new Floating(loot.x(), loot.y() + 8 + line * 13, texts.get("loot.line",
                ShortNumber.format(amount), name), color, time));
    }

    /** Beute steht in Weltkoordinaten dort, wo sie herkommt. */
    public void drawWorld(Overlay overlay, Batch batch) {
        for (Floating line : floating) {
            float age = (float) ((time - line.born()) / FLOAT_SECONDS);
            fade.set(line.color());
            fade.a = Math.min(1, (1 - age) * 3);
            overlay.drawNumber(batch, line.text(), Math.round(line.x()), Math.round(line.y() + 26 + age * 14), fade);
        }
    }

    /**
     * Spalte am rechten Rand unter den Balken der Mitspieler, dazu kurze Meldungen.
     *
     * @param covered ob gerade ein Fenster über der Bildmitte liegt
     */
    public void draw(Overlay overlay, Batch batch, GameClient client, boolean covered) {
        int top = PixelViewport.HEIGHT - 6 - Hud.partyHeight(client);
        boolean inDungeon = client.dungeon() != null;
        Resources amounts = inDungeon ? client.haul() : client.base().stock();
        boolean cores = amounts.core() > 0;
        int lines = 2 + (cores ? 4 : 3) + (inDungeon ? 1 : 0);
        overlay.drawPanel(batch, LEFT, top - lines * LINE - 5, WIDTH, lines * LINE + 6);
        int y = top - 2;
        drawLine(overlay, batch, y, MapArt.ICON_GOLD, ShortNumber.format(client.purse().gold()), Color.WHITE);
        y -= LINE;
        int maxPotions = client.balancing().maxPotions(client.base().level(BuildingType.ALCHEMIST));
        drawLine(overlay, batch, y, MapArt.ICON_POTION,
                texts.get("hud.potions", client.purse().potions(), maxPotions), Color.WHITE);
        y -= LINE;
        if (inDungeon) {
            overlay.drawText(batch, texts.get("hud.haul"), LEFT + 4, y, Color.GOLD);
            y -= LINE;
        }
        long capacity = client.rules().capacity(client.base());
        for (Resource resource : Resource.values()) {
            if (resource == Resource.CORE && !cores) {
                continue;
            }
            long amount = amounts.get(resource);
            String text = inDungeon ? ShortNumber.format(amount)
                    : texts.get("hud.stock", ShortNumber.format(amount), ShortNumber.format(capacity));
            drawLine(overlay, batch, y, MapArt.iconOf(resource), text,
                    !inDungeon && amount >= capacity ? FULL : Color.WHITE);
            y -= LINE;
        }
        if (time < noticeEnd && !covered) {
            overlay.drawLine(batch, notice, NOTICE_TOP, Color.GOLD);
        }
        if (saveFailed) {
            overlay.drawLine(batch, texts.get("save.failed"), NOTICE_TOP - 18, Color.SALMON);
        } else if (time < savedEnd) {
            overlay.drawText(batch, texts.get("save.done"), LEFT + 4, y - 4, Color.LIGHT_GRAY);
        }
    }

    private void drawLine(Overlay overlay, Batch batch, int top, int icon, String text, Color color) {
        art.drawIcon(batch, icon, LEFT + 4, top - 12);
        overlay.drawText(batch, text, LEFT + 20, top, color);
    }
}
