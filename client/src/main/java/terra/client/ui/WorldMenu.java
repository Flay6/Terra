package terra.client.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;

import terra.server.save.SaveException;
import terra.server.save.WorldSave;
import terra.server.save.Worlds;
import terra.shared.world.MapNode;

/** Auswahl der Welt vor dem Spielen: fortsetzen, neu beginnen oder löschen. */
public final class WorldMenu implements Menu {
    public static final int SLOTS = 5;

    /**
     * Ein Platz für eine Welt.
     *
     * @param save    Spielstand oder {@code null}, wenn der Platz frei oder die Welt nicht lesbar ist
     * @param problem Grund, aus dem sie nicht lesbar ist, sonst {@code null}
     */
    public record Slot(WorldSave save, SaveException.Problem problem) {
        public boolean isEmpty() {
            return save == null && problem == null;
        }
    }

    private static final int TITLE_TOP = 310;
    private static final int FIRST_TOP = 250;
    private static final int SPACING = 26;
    private static final int TEXT_HEIGHT = 16;
    private static final int MESSAGE_TOP = 105;

    private final Worlds worlds;
    private final List<Slot> slots = new ArrayList<>();
    private int selected;
    private boolean confirming;
    private String message = "";

    /** @param number zuerst gewählter Platz */
    public WorldMenu(Worlds worlds, int number) {
        this.worlds = worlds;
        this.selected = number - 1;
        reload();
    }

    /** Ordnername der Welt auf Platz {@code number}, gezählt ab 1. */
    public static String idOf(int number) {
        return "world-" + number;
    }

    /** Liest alle Plätze neu ein. */
    public void reload() {
        slots.clear();
        confirming = false;
        for (int number = 1; number <= SLOTS; number++) {
            slots.add(read(idOf(number)));
        }
    }

    private Slot read(String id) {
        if (!worlds.exists(id)) {
            return new Slot(null, null);
        }
        try {
            return new Slot(worlds.peek(id), null);
        } catch (SaveException e) {
            return new Slot(null, e.problem());
        }
    }

    public Slot slot() {
        return slots.get(selected);
    }

    /** Gewählter Platz, gezählt ab 1. */
    public int number() {
        return selected + 1;
    }

    public void showMessage(String text) {
        message = text;
    }

    /** Wartet das Menü auf die Bestätigung, dass die gewählte Welt gelöscht werden soll? */
    public boolean isConfirming() {
        return confirming;
    }

    /** Fragt nach, ob die gewählte Welt gelöscht werden soll. Auf einem freien Platz passiert nichts. */
    public void askDelete() {
        message = "";
        confirming = !slot().isEmpty();
    }

    public void cancelDelete() {
        confirming = false;
    }

    /** Löscht die gewählte Welt endgültig, aber nur nach {@link #askDelete}. */
    public void delete() throws SaveException {
        if (!confirming) {
            return;
        }
        confirming = false;
        worlds.delete(idOf(number()));
        reload();
    }

    @Override
    public void move(int step) {
        if (!confirming) {
            selected = Math.floorMod(selected + step, SLOTS);
        }
    }

    @Override
    public boolean selectAt(int y) {
        // Solange nachgefragt wird, zählt nur die Tastatur. Ein Klick daneben soll nichts löschen.
        int index = Math.floorDiv(FIRST_TOP + (SPACING - TEXT_HEIGHT) / 2 - y, SPACING);
        if (confirming || index < 0 || index >= SLOTS) {
            return false;
        }
        selected = index;
        return true;
    }

    public void draw(Overlay overlay, Batch batch, Texts texts, boolean hosting) {
        overlay.drawLine(batch, texts.get(hosting ? "worlds.host" : "worlds.single"), TITLE_TOP, Color.GOLD);
        for (int i = 0; i < SLOTS; i++) {
            String label = describe(texts, i + 1, slots.get(i));
            overlay.drawLine(batch, i == selected ? "> " + label + " <" : label, FIRST_TOP - i * SPACING,
                    i == selected ? Color.GOLD : Color.WHITE);
        }
        overlay.drawLine(batch, confirming ? texts.get("worlds.confirm", number()) : message, MESSAGE_TOP,
                Color.SALMON);
        overlay.drawBottom(batch, texts.get(confirming ? "hint.worlds_confirm" : "hint.worlds"));
    }

    private static String describe(Texts texts, int number, Slot slot) {
        if (slot.isEmpty()) {
            return texts.get("worlds.empty", number);
        }
        if (slot.problem() != null) {
            return texts.get("worlds.unreadable", number,
                    texts.get("save." + slot.problem().name().toLowerCase(Locale.ROOT)));
        }
        List<Integer> completed = slot.save().completed();
        int highest = completed.stream().mapToInt(MapNode::levelOf).max().orElse(0);
        int buildings = slot.save().base().levels().stream().mapToInt(Integer::intValue).sum();
        if (completed.isEmpty()) {
            return texts.get("worlds.started", number, buildings);
        }
        return texts.get("worlds.saved", number, completed.size(), highest, buildings);
    }
}
