package terra.server.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import terra.server.save.SaveException;
import terra.server.save.UnsavedWorld;
import terra.server.save.WorldFolder;
import terra.server.save.WorldSave;
import terra.server.save.Worlds;
import terra.shared.base.BaseState;
import terra.shared.base.BuildingType;
import terra.shared.base.Resource;
import terra.shared.base.Resources;
import terra.shared.combat.Balancing;
import terra.shared.entity.InputButtons;
import terra.shared.entity.PlayerInput;
import terra.shared.net.DisconnectReason;
import terra.shared.net.Message;
import terra.shared.world.MapNode;
import terra.shared.world.WorldMap;

/** Ausbauen, handeln und speichern, gesteuert wie von echten Clients. */
class BaseFlowTest {
    private static final Balancing BALANCING = new Balancing(GameServerTest.DATA);
    private static final Resources STOCK = new Resources(100, 100, 100, 0);
    private static final WorldSave RICH = new WorldSave(42, 1, List.of(),
            new BaseState(List.of(1, 0, 1, 1, 0, 2), STOCK), 100);
    /** So weit liegen die Eingänge der Häuser links und rechts vom Startpunkt. */
    private static final int WALK_TICKS = 110;

    private GameServer server = new GameServer(GameServerTest.DATA, RICH, new UnsavedWorld());
    private final List<TestPlayer> players = new ArrayList<>();

    @Test
    void newPlayerLearnsStateOfTheBase() {
        TestPlayer player = join();
        assertEquals(RICH.base(), base(player));
        assertEquals(Message.Purse.EMPTY, purse(player));
    }

    @Test
    void sellingIsSharedAndPaysForUpgrades() {
        TestPlayer seller = join();
        TestPlayer friend = join();
        sell(seller, 9);
        long price = BALANCING.sellPrice(Resource.WOOD, 2);
        assertEquals(10, base(friend).stock().wood());
        assertEquals(9 * (price / 2), purse(friend).gold());
        assertEquals(9 * price, purse(friend).gold() + purse(seller).gold());

        // Nur noch ein Bündel da, das zweite gibt es nicht mehr.
        sell(seller, 2);
        assertEquals(0, base(friend).stock().wood());
        long gold = purse(seller).gold();
        seller.send(new Message.Trade(Resource.WOOD, true));
        run(2);
        assertEquals(10, base(friend).stock().wood());
        assertEquals(gold - BALANCING.buyPrice(Resource.WOOD, 2), purse(seller).gold());
        assertEquals(10 * (price / 2), purse(friend).gold());
    }

    @Test
    void upgradeNeedsMoneyPresenceAndTheRightLevel() {
        TestPlayer player = join();
        walk(player, InputButtons.LEFT, WALK_TICKS);
        walk(player, InputButtons.UP, 40);
        player.send(new Message.Upgrade(BuildingType.FORGE, 1));
        run(2);
        assertEquals(RICH.base(), base(player), "ohne Gold");

        walk(player, InputButtons.DOWN, 90);
        for (int i = 0; i < 10; i++) {
            player.send(new Message.Trade(Resource.ORE, false));
        }
        player.send(new Message.Upgrade(BuildingType.FORGE, 1));
        run(2);
        long gold = purse(player).gold();
        assertEquals(10 * BALANCING.sellPrice(Resource.ORE, 2), gold);
        assertEquals(0, base(player).level(BuildingType.FORGE), "zu weit weg");

        player.send(new Message.Trade(Resource.ORE, true));
        run(2);
        gold = purse(player).gold();
        walk(player, InputButtons.UP, 90);
        player.send(new Message.Upgrade(BuildingType.FORGE, 2));
        run(2);
        assertEquals(0, base(player).level(BuildingType.FORGE), "Stufe übersprungen");
        // Zwei Klicks im selben Moment bauen nur eine Stufe.
        player.send(new Message.Upgrade(BuildingType.FORGE, 1));
        player.send(new Message.Upgrade(BuildingType.FORGE, 1));
        run(2);
        assertEquals(1, base(player).level(BuildingType.FORGE));
        assertEquals(gold - BALANCING.upgradeGold(BuildingType.FORGE, 1), purse(player).gold());
        assertEquals(new Resources(100, 100, 10, 0).minus(BALANCING.upgradeCost(BuildingType.FORGE, 1)),
                base(player).stock());
        assertTrue(player.connection.isOpen());
    }

    @Test
    void potionsAreLimitedAndOnlyForTheWounded() {
        TestPlayer player = join();
        sell(player, 9);
        walk(player, InputButtons.UP, 40);
        walk(player, InputButtons.RIGHT, 2 * WALK_TICKS);
        walk(player, InputButtons.UP, 40);
        for (int i = 0; i < 4; i++) {
            player.send(new Message.BuyPotion());
        }
        run(2);
        int most = BALANCING.maxPotions(1);
        assertEquals(new Message.Purse(9 * BALANCING.sellPrice(Resource.WOOD, 2) - most * BALANCING.potionGold(), most),
                purse(player));
        player.send(new Message.DrinkPotion());
        run(2);
        assertEquals(most, purse(player).potions());
    }

    @Test
    void worldSurvivesRestart(@TempDir Path home) throws SaveException {
        Worlds worlds = new Worlds(home);
        int node = new WorldMap(42, GameServerTest.DATA.worldMap()).nodes(1).getFirst().id();
        WorldSave start = new WorldSave(42, 1, List.of(node), RICH.base(), 100);
        open(worlds, start);
        TestPlayer anna = join();
        TestPlayer ben = join();
        anna.weapon = 1;
        sell(anna, 9);
        Message.Purse annas = purse(anna);
        Message.Purse bens = purse(ben);
        assertTrue(annas.gold() > bens.gold());
        // Ben geht und kommt sofort wieder, noch bevor seine Datei geschrieben sein muss.
        ben.connection.close();
        players.remove(ben);
        run(1);
        assertEquals(bens, purse(join(ben.identity)));
        assertTrue(anna.last(Message.WorldSaved.class) == null || anna.last(Message.WorldSaved.class).success());
        server.stop(DisconnectReason.SERVER_CLOSED);
        players.clear();

        WorldSave saved = worlds.peek("welt");
        assertTrue(saved.clock() > 100);
        assertEquals(10, saved.base().stock().wood());
        open(worlds, start);
        TestPlayer again = join(anna.identity);
        assertEquals(annas, purse(again));
        assertEquals(1, again.state.weapon());
        assertEquals(saved.base(), base(again));
        assertEquals(List.of(node), again.last(Message.NodesCompleted.class).nodes());
        assertEquals(Message.Purse.EMPTY, purse(join()));

        // Mit fremdem Schlüssel kommt niemand an Bens Charakter.
        TestPlayer thief = new TestPlayer(server, new TestIdentity(ben.identity.id(), TestIdentity.create().keys()));
        players.add(thief);
        run(3);
        assertEquals(DisconnectReason.WRONG_IDENTITY, thief.last(Message.Disconnect.class).reason());
        server.stop(DisconnectReason.SERVER_CLOSED);
    }

    /** Beenden mitten im Dungeon verliert weder Fortschritt noch Charakter und lässt die Welt schließen. */
    @Test
    void stoppingInsideDungeonSaves(@TempDir Path home) throws SaveException {
        Worlds worlds = new Worlds(home);
        open(worlds, RICH);
        TestPlayer player = join();
        sell(player, 9);
        Message.Purse purse = purse(player);
        walk(player, InputButtons.UP, 40);
        walk(player, InputButtons.RIGHT, WALK_TICKS);
        walk(player, InputButtons.UP, 60);
        player.send(new Message.StartDungeon(new WorldMap(42, GameServerTest.DATA.worldMap()).nodes(1)
                .getFirst().id()));
        run(3);
        assertTrue(player.node != MapNode.BASE);
        server.stop(DisconnectReason.SERVER_CLOSED);
        players.clear();
        open(worlds, RICH);
        assertEquals(purse, purse(join(player.identity)));
        server.stop(DisconnectReason.SERVER_CLOSED);
    }

    private void open(Worlds worlds, WorldSave fresh) throws SaveException {
        WorldFolder folder = worlds.open("welt", fresh);
        server = new GameServer(GameServerTest.DATA, folder.world(), folder);
    }

    /** Geht zum Händler und verkauft Holz. */
    private void sell(TestPlayer player, int count) {
        if (player.sequence < 50) {
            walk(player, InputButtons.LEFT, WALK_TICKS);
            walk(player, InputButtons.DOWN, 40);
        }
        for (int i = 0; i < count; i++) {
            player.send(new Message.Trade(Resource.WOOD, false));
        }
        run(2);
    }

    private static BaseState base(TestPlayer player) {
        return player.last(Message.BaseStatus.class).base();
    }

    private static Message.Purse purse(TestPlayer player) {
        return player.last(Message.Purse.class);
    }

    private TestPlayer join() {
        return join(TestIdentity.create());
    }

    private TestPlayer join(TestIdentity identity) {
        TestPlayer player = new TestPlayer(server, identity);
        players.add(player);
        run(2);
        return player;
    }

    private void walk(TestPlayer player, int buttons, int ticks) {
        player.buttons = buttons;
        run(ticks);
        player.buttons = 0;
        run(3);
    }

    private void run(int ticks) {
        for (int i = 0; i < ticks; i++) {
            for (TestPlayer player : players) {
                if (player.visit > 0) {
                    player.send(new Message.Inputs(player.visit, 0, List.of(new Message.Input(++player.sequence,
                            new PlayerInput(player.buttons, 0, player.weapon, 0)))));
                }
            }
            server.tick();
            players.forEach(TestPlayer::read);
        }
    }
}
