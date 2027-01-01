package terra.server.base;

import java.util.List;

import terra.server.entity.ServerPlayer;
import terra.shared.base.BaseRules;
import terra.shared.base.BaseState;
import terra.shared.base.BuildingType;
import terra.shared.base.Resource;
import terra.shared.base.Resources;
import terra.shared.combat.Balancing;
import terra.shared.core.GameConstants;
import terra.shared.data.GameData;
import terra.shared.entity.PlayerStats;

/** Gemeinsame Basis mit Lager. Was nicht erlaubt ist, bleibt ohne Wirkung. */
public final class HomeBase {
    private final Balancing balancing;
    private final BaseRules rules;
    private final int potionPauseTicks;
    private BaseState state;

    public HomeBase(BaseState state, GameData data) {
        this.state = state;
        balancing = new Balancing(data);
        rules = new BaseRules(balancing);
        potionPauseTicks = GameConstants.ticks(data.base().potionPauseSeconds());
    }

    public BaseState state() {
        return state;
    }

    /** Werte aller Figuren beim jetzigen Ausbau. */
    public PlayerStats stats() {
        return balancing.playerStats(state);
    }

    /** Baut auf genau diese Stufe aus. Hat ein Mitspieler das gerade schon getan, passiert nichts. */
    public void upgrade(ServerPlayer player, BuildingType type, int level) {
        if (level != state.level(type) + 1 || rules.upgrade(state, player.gold(), type) != null) {
            return;
        }
        player.addGold(-balancing.upgradeGold(type, level));
        state = state.withLevel(type, level).withStock(state.stock().minus(balancing.upgradeCost(type, level)));
    }

    public void buy(ServerPlayer player, Resource resource) {
        if (rules.buy(state, player.gold(), resource) == null) {
            player.addGold(-balancing.buyPrice(resource, state.level(BuildingType.TRADER)));
            change(resource, balancing.tradeAmount());
        }
    }

    /** Das Lager gehört allen, darum teilen sich alle Anwesenden den Erlös. Ein Rest geht an den Verkäufer. */
    public void sell(ServerPlayer seller, Resource resource, List<ServerPlayer> everyone) {
        if (rules.sell(state, resource) == null) {
            long price = balancing.sellPrice(resource, state.level(BuildingType.TRADER));
            long share = price / everyone.size();
            everyone.forEach(player -> player.addGold(share));
            seller.addGold(price - share * everyone.size());
            change(resource, -balancing.tradeAmount());
        }
    }

    public void buyPotion(ServerPlayer player) {
        if (rules.buyPotion(state, player.gold(), player.potions()) == null) {
            player.addGold(-balancing.potionGold());
            player.addPotion();
        }
    }

    public void drinkPotion(ServerPlayer player, int tick) {
        player.drinkPotion(balancing.potionHeal(state.level(BuildingType.ALCHEMIST)), tick, potionPauseTicks);
    }

    /** Legt Rohstoffe ins Lager und meldet, wie viel davon Platz hatte. */
    public Resources store(Resources resources) {
        Resources before = state.stock();
        state = state.withStock(before.plus(resources).atMost(rules.capacity(state)));
        return state.stock().minus(before);
    }

    private void change(Resource resource, long amount) {
        state = state.withStock(state.stock().with(resource, state.stock().get(resource) + amount));
    }
}
