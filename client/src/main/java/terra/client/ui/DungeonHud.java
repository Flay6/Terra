package terra.client.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;

import terra.client.net.GameClient;
import terra.client.render.PixelViewport;
import terra.shared.base.BuildingType;
import terra.shared.base.Resources;
import terra.shared.core.GameConstants;
import terra.shared.core.ShortNumber;
import terra.shared.data.WorldMapConfig;
import terra.shared.dungeon.Dungeon;
import terra.shared.dungeon.Room;
import terra.shared.dungeon.RoomType;
import terra.shared.dungeon.RunePuzzle;
import terra.shared.entity.PlayerState;
import terra.shared.net.DungeonResult;
import terra.shared.net.Message;
import terra.shared.world.MapNode;
import terra.shared.world.Pathfinder.Tile;
import terra.shared.world.TileMap;
import terra.shared.world.TileType;

/** Anzeigen rund um den Dungeon: Hinweis am Portal, Bereit-Abfrage, Zeichen von Mitspielern, Aufgabe im Raum und Auswertung. */
public final class DungeonHud {
    private static final int TITLE_TOP = PixelViewport.HEIGHT - 24;
    private static final int LINE = 17;
    private static final int HINT_TOP = 84;
    private static final int PANEL_WIDTH = 400;
    private static final int PANEL_TOP = 316;
    private static final float RESULT_SECONDS = 12;

    private final WorldMapConfig config;
    private Message.DungeonEnded result;
    private float resultSeconds;

    public DungeonHud(WorldMapConfig config) {
        this.config = config;
    }

    public void update(GameClient client, float delta) {
        resultSeconds = Math.max(0, resultSeconds - delta);
        if (client.lastResult() != result) {
            result = client.lastResult();
            resultSeconds = RESULT_SECONDS;
        }
        if (client.dungeon() != null) {
            resultSeconds = 0;
        }
    }

    public void draw(Overlay overlay, Batch batch, Texts texts, GameClient client) {
        if (client.dungeon() != null) {
            overlay.drawLine(batch, name(texts, client, client.progress().activeNode()), TITLE_TOP, Color.GOLD);
            String task = task(client);
            if (task != null) {
                overlay.drawLine(batch, texts.get("dungeon.task." + task), TITLE_TOP - LINE, Color.WHITE);
            }
        } else if (client.progress().activeNode() != MapNode.BASE) {
            overlay.drawLine(batch, texts.get("dungeon.waiting", name(texts, client, client.progress().activeNode())),
                    TITLE_TOP, Color.GOLD);
        }
        if (client.readyCheck().isRunning()) {
            drawReadyCheck(overlay, batch, texts, client);
        } else if (resultSeconds > 0) {
            drawResult(overlay, batch, texts, client);
        } else {
            drawHint(overlay, batch, texts, client);
        }
    }

    private String name(Texts texts, GameClient client, int node) {
        return NodeTexts.name(texts, config, client.worldMap().node(node));
    }

    private static String task(GameClient client) {
        Dungeon dungeon = client.dungeon();
        PlayerState state = client.prediction().state();
        if (state.isOut()) {
            return null;
        }
        Room room = dungeon.roomAt(state.x(), state.y());
        if (room == null) {
            return null;
        }
        TileMap map = dungeon.map();
        boolean closed = room.gates().stream().anyMatch(gate -> map.get(gate.x(), gate.y()) == TileType.GATE);
        return switch (room.type()) {
            case START -> "start";
            case COMBAT -> closed ? "combat" : null;
            case TRAP -> "trap";
            case PUZZLE -> isSolved(room, map) ? null : "puzzle";
            case TREASURE -> isAt(room, map, TileType.CHEST) ? "treasure" : null;
            case GOAL, BOSS -> isAt(room, map, TileType.PORTAL) ? "exit"
                    : room.type() == RoomType.BOSS ? "boss" : "goal";
        };
    }

    private static boolean isSolved(Room room, TileMap map) {
        int state = 0;
        for (int i = 0; i < room.objects().size(); i++) {
            Tile rune = room.objects().get(i);
            state |= map.get(rune.x(), rune.y()) == TileType.RUNE_ON ? 1 << i : 0;
        }
        return RunePuzzle.isSolved(state, room.objects().size());
    }

    /** Nach der Lösung lassen sich die Runen nicht mehr umschalten. */
    private static boolean isSolvedRune(GameClient client, Tile rune) {
        return client.dungeon().rooms().stream()
                .anyMatch(room -> room.objects().contains(rune) && isSolved(room, client.map()));
    }

    private static boolean isAt(Room room, TileMap map, TileType type) {
        return room.objects().stream().anyMatch(tile -> map.get(tile.x(), tile.y()) == type);
    }

    private void drawHint(Overlay overlay, Batch batch, Texts texts, GameClient client) {
        int top = HINT_TOP + 2 * LINE;
        for (GameClient.MapPing ping : client.pings()) {
            if (!ping.player().equals(client.self())) {
                overlay.drawLine(batch, texts.get("map.pinged", ping.player().name(), name(texts, client, ping.node())),
                        top, WorldMapScreen.colorOf(ping.player().slot()));
                top += LINE;
            }
        }
        BuildingType building = client.building();
        if (building != null) {
            int level = client.base().level(building);
            String key = building == BuildingType.PORTAL ? "use.upgrade_portal"
                    : level == 0 ? "use.site" : "use.building";
            overlay.drawLine(batch, texts.get(key, BaseTexts.name(texts, building), level),
                    HINT_TOP, Color.GOLD);
        }
        Tile tile = client.usable();
        if (tile == null) {
            return;
        }
        String hint = switch (client.map().get(tile.x(), tile.y())) {
            case CHEST -> texts.get("use.chest");
            case RUNE_OFF, RUNE_ON -> isSolvedRune(client, tile) ? "" : texts.get("use.rune");
            case PORTAL -> portalHint(texts, client, tile);
            default -> "";
        };
        overlay.drawLine(batch, hint, building == null ? HINT_TOP : HINT_TOP + LINE, Color.GOLD);
    }

    private String portalHint(Texts texts, GameClient client, Tile tile) {
        if (client.dungeon() != null) {
            return texts.get(client.dungeon().goal().objects().contains(tile) ? "use.exit" : "use.abandon");
        }
        return texts.get(client.progress().activeNode() == MapNode.BASE ? "use.portal" : "use.portal_busy");
    }

    /** Über der Weltkarte steht nur die Bereit-Abfrage. */
    public void drawOverMap(Overlay overlay, Batch batch, Texts texts, GameClient client) {
        if (client.readyCheck().isRunning()) {
            drawReadyCheck(overlay, batch, texts, client);
        }
    }

    private void drawReadyCheck(Overlay overlay, Batch batch, Texts texts, GameClient client) {
        Message.ReadyCheck check = client.readyCheck();
        List<String> lines = new ArrayList<>();
        boolean leaving = check.node() == MapNode.BASE;
        lines.add(leaving ? texts.get("ready.leave") : texts.get("ready.start", name(texts, client, check.node())));
        boolean concerned = leaving == (client.dungeon() != null);
        if (concerned) {
            addName(lines, texts, check, client.self(), client.prediction().state());
            client.others(0).forEach(other -> addName(lines, texts, check, other.info(), other.state()));
        }
        int seconds = Math.max(0, (check.endTick() - client.lastServerTick()) / GameConstants.TICKS_PER_SECOND);
        lines.add(texts.get(client.isAsked() ? "ready.keys" : "ready.wait", seconds));
        drawPanel(overlay, batch, lines);
    }

    private static void addName(List<String> lines, Texts texts, Message.ReadyCheck check,
                                Message.PlayerJoined player, PlayerState state) {
        boolean ready = check.isReady(player.slot());
        String key = state.isOut() && ready ? "ready.out" : ready ? "ready.yes" : "ready.open";
        lines.add(texts.get(key, player.name()));
    }

    private void drawResult(Overlay overlay, Batch batch, Texts texts, GameClient client) {
        List<String> lines = new ArrayList<>();
        lines.add(texts.get("result." + result.result().name().toLowerCase(Locale.ROOT)));
        lines.add(name(texts, client, result.node()));
        lines.add(texts.get("result.time", String.format(Locale.ROOT, "%d:%02d", result.seconds() / 60,
                result.seconds() % 60)));
        lines.add(texts.get("result.kills", result.kills()));
        lines.add(texts.get("result.chests", result.chests(), result.allChests()));
        lines.add(texts.get("result.gold", ShortNumber.format(result.gold())));
        lines.add(texts.get("result.found", BaseTexts.list(texts, result.found())));
        if (!result.lost().isEmpty()) {
            lines.add(texts.get("result.lost", BaseTexts.list(texts, result.lost())));
        }
        Resources wasted = result.found().minus(result.lost()).minus(result.stored());
        if (!wasted.isEmpty()) {
            lines.add(texts.get("result.wasted", BaseTexts.list(texts, wasted)));
        }
        if (result.result() == DungeonResult.COMPLETED) {
            lines.add(texts.get("result.unlocked"));
        }
        drawPanel(overlay, batch, lines);
    }

    private static void drawPanel(Overlay overlay, Batch batch, List<String> lines) {
        int height = lines.size() * LINE + 14;
        overlay.drawPanel(batch, (PixelViewport.WIDTH - PANEL_WIDTH) / 2, PANEL_TOP - height, PANEL_WIDTH, height);
        for (int i = 0; i < lines.size(); i++) {
            overlay.drawLine(batch, lines.get(i), PANEL_TOP - 8 - i * LINE, i == 0 ? Color.GOLD : Color.WHITE);
        }
    }
}
