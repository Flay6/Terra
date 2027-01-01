package terra.client.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;

import terra.client.net.GameClient;
import terra.client.render.MapArt;
import terra.client.render.PixelViewport;
import terra.shared.base.BaseRules.Obstacle;
import terra.shared.base.BaseState;
import terra.shared.base.BuildingType;
import terra.shared.base.Resource;
import terra.shared.base.Resources;
import terra.shared.combat.Balancing;
import terra.shared.core.ShortNumber;
import terra.shared.data.BaseConfig;

/** Fenster eines Gebäudes: Wirkung, Kosten des nächsten Ausbaus und was es dort sonst zu tun gibt. */
public final class BasePanel implements Menu {
    /** @param obstacle Grund, aus dem es gerade nicht geht, sonst {@code null} */
    private record Entry(String label, Obstacle obstacle, Runnable action) {
    }

    private static final int WIDTH = 400;
    private static final int LEFT = (PixelViewport.WIDTH - WIDTH) / 2;
    private static final int TOP = 312;
    private static final int LINE = 18;
    private static final int PADDING = 10;
    private static final int FIRST_ENTRY_TOP = TOP - 6 * LINE;
    private static final Color QUIET = new Color(0.72f, 0.78f, 0.76f, 1);

    private final BaseConfig config;
    private final MapArt art;
    private final Texts texts;
    private GameClient client;
    private BuildingType type;
    private int selected;
    private int visit;
    private float health;

    public BasePanel(BaseConfig config, MapArt art, Texts texts) {
        this.config = config;
        this.art = art;
        this.texts = texts;
    }

    public boolean isOpen() {
        return type != null;
    }

    public void open(GameClient newClient, BuildingType building) {
        client = newClient;
        type = building;
        selected = 0;
        visit = client.visit();
        health = client.prediction().state().health();
    }

    public void close() {
        type = null;
    }

    /** Schließt sich von selbst, sobald die Figur nicht mehr davor steht oder angegriffen wird. */
    public void update() {
        if (!isOpen()) {
            return;
        }
        if (client.status() != GameClient.Status.PLAYING || client.visit() != visit || client.building() != type
                || client.prediction().state().health() < health) {
            close();
            return;
        }
        health = client.prediction().state().health();
    }

    @Override
    public void move(int step) {
        selected = Math.floorMod(selected + step, entries().size());
    }

    @Override
    public boolean selectAt(int y) {
        int index = Math.floorDiv(FIRST_ENTRY_TOP + 2 - y, LINE);
        if (!isOpen() || index < 0 || index >= entries().size()) {
            return false;
        }
        selected = index;
        return true;
    }

    /** Führt den gewählten Eintrag aus. Geht er gerade nicht, steht der Grund schon darunter. */
    public void activate() {
        Entry entry = entries().get(selected);
        if (entry.obstacle() == null) {
            entry.action().run();
        }
    }

    private List<Entry> entries() {
        List<Entry> entries = new ArrayList<>();
        BaseState base = client.base();
        long gold = client.purse().gold();
        Balancing balancing = client.balancing();
        int level = base.level(type);
        String upgrade = level == BuildingType.MAX_LEVEL ? texts.get("panel.complete")
                : level == 0 ? texts.get("panel.build") : texts.get("panel.upgrade", level + 1);
        entries.add(new Entry(upgrade, client.rules().upgrade(base, gold, type), () -> client.upgrade(type)));
        if (type == BuildingType.ALCHEMIST) {
            int potions = client.purse().potions();
            entries.add(new Entry(texts.get("panel.potion", balancing.potionGold(), potions, balancing.maxPotions(level)),
                    client.rules().buyPotion(base, gold, potions), client::buyPotion));
        } else if (type == BuildingType.TRADER) {
            for (boolean buy : new boolean[] {false, true}) {
                for (Resource resource : Resource.values()) {
                    if (resource.isTradable()) {
                        entries.add(trade(base, gold, balancing, resource, buy, level));
                    }
                }
            }
        }
        return entries;
    }

    private Entry trade(BaseState base, long gold, Balancing balancing, Resource resource, boolean buy, int level) {
        long price = buy ? balancing.buyPrice(resource, level) : balancing.sellPrice(resource, level);
        return new Entry(texts.get(buy ? "panel.buy" : "panel.sell", balancing.tradeAmount(),
                texts.get("resource." + resource.id()), ShortNumber.format(price)),
                buy ? client.rules().buy(base, gold, resource) : client.rules().sell(base, resource),
                () -> client.trade(resource, buy));
    }

    public void draw(Overlay overlay, Batch batch) {
        List<Entry> entries = entries();
        Balancing balancing = client.balancing();
        int level = client.base().level(type);
        boolean complete = level == BuildingType.MAX_LEVEL;
        int height = (7 + entries.size()) * LINE + 2 * PADDING;
        overlay.drawPanel(batch, LEFT, TOP + PADDING - height, WIDTH, height);
        int x = LEFT + PADDING;
        overlay.drawText(batch, texts.get(level == 0 ? "panel.title_site" : "panel.title",
                BaseTexts.name(texts, type), level, BuildingType.MAX_LEVEL), x, TOP, Color.GOLD);
        overlay.drawText(batch, texts.get("building." + type.id() + ".info"), x, TOP - LINE, QUIET);
        overlay.drawText(batch, texts.get("panel.now", BaseTexts.effect(texts, config, balancing, type, level)),
                x, TOP - 2 * LINE, Color.WHITE);
        if (!complete) {
            overlay.drawText(batch, texts.get("panel.next", level + 1,
                    BaseTexts.effect(texts, config, balancing, type, level + 1)), x, TOP - 3 * LINE, Color.WHITE);
            drawCost(overlay, batch, x, TOP - 4 * LINE, balancing.upgradeGold(type, level + 1),
                    balancing.upgradeCost(type, level + 1));
        }
        for (int i = 0; i < entries.size(); i++) {
            Entry entry = entries.get(i);
            Color color = entry.obstacle() != null ? QUIET : i == selected ? Color.GOLD : Color.WHITE;
            overlay.drawText(batch, i == selected ? "> " + entry.label() : entry.label(), x + (i == selected ? 0 : 12),
                    FIRST_ENTRY_TOP - i * LINE, color);
        }
        Obstacle obstacle = entries.get(selected).obstacle();
        if (obstacle != null) {
            overlay.drawText(batch, texts.get("obstacle." + obstacle.name().toLowerCase(Locale.ROOT)), x,
                    FIRST_ENTRY_TOP - entries.size() * LINE, obstacle == Obstacle.MAX_LEVEL ? Color.WHITE : Color.SALMON);
        }
        overlay.drawHelp(batch, texts.get("hint.panel"));
    }

    private void drawCost(Overlay overlay, Batch batch, int left, int top, long gold, Resources cost) {
        overlay.drawText(batch, texts.get("panel.cost"), left, top, Color.WHITE);
        int x = drawAmount(overlay, batch, left + 58, top, MapArt.ICON_GOLD, gold, client.purse().gold() >= gold);
        for (Resource resource : Resource.values()) {
            long amount = cost.get(resource);
            if (amount > 0) {
                x = drawAmount(overlay, batch, x, top, MapArt.iconOf(resource), amount,
                        client.base().stock().get(resource) >= amount);
            }
        }
    }

    private int drawAmount(Overlay overlay, Batch batch, int x, int top, int icon, long amount, boolean enough) {
        art.drawIcon(batch, icon, x, top - 13);
        overlay.drawText(batch, ShortNumber.format(amount), x + 16, top, enough ? Color.WHITE : Color.SALMON);
        return x + 64;
    }
}
