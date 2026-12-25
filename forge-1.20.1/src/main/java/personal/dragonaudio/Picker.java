package personal.dragonaudio;

import java.nio.file.Path;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;

/** A searchable list that returns to the console after one choice. */
final class Picker extends Screen {
    record Option(String label, Runnable choose, Runnable preview) {}
    private final Console owner;
    private final List<Option> options;
    private final Consumer<List<Path>> drop;
    private final String hint;
    private List<Option> shown;
    private String query = "";
    private int page;

    Picker(Console owner, String title, String hint, List<Option> options, Consumer<List<Path>> drop) {
        super(Console.t(title));
        this.owner = owner; this.hint = hint; this.options = options; this.drop = drop; shown = options;
    }

    @Override protected void init() {
        int w = Math.min(490, width - 24), x = (width - w) / 2, top = 40;
        if (options.size() > 14) {
            var search = new EditBox(font, x, top, w - 2, 18, Console.t("Search"));
            search.setHint(Console.t("Search"));
            search.setValue(query);
            search.setResponder(text -> { if (!text.equals(query)) { query = text; page = 0; filter(); rebuildWidgets(); } });
            addRenderableWidget(search);
            setInitialFocus(search);
            top += 23;
        }
        int rows = Math.max(1, (height - top - 30) / 21), pages = Math.max(1, (shown.size() + rows - 1) / rows);
        page = Clamp.value(page, 0, pages - 1);
        for (int i = page * rows; i < Math.min(shown.size(), (page + 1) * rows); i++) {
            var option = shown.get(i);
            int y = top + i % rows * 21, side = option.preview() == null ? 0 : 46;
            button(x, y, w - 2 - side, font.plainSubstrByWidth(option.label(), w - 14 - side), () -> {
                option.choose().run();
                if (minecraft.screen == this) onClose();
            });
            if (side > 0) button(x + w - 46, y, 44, "Play", option.preview());
        }
        if (pages > 1) {
            button(x, height - 23, 42, "‹", () -> { page = Math.floorMod(page - 1, pages); rebuildWidgets(); });
            button(x + 44, height - 23, 64, (page + 1) + "/" + pages + "  ›", () -> { page = (page + 1) % pages; rebuildWidgets(); });
        }
        button(x + w - 58, height - 23, 58, "Back", this::onClose);
    }

    private void filter() {
        String[] words = Library.norm(query).split(" ");
        shown = options.stream().filter(o -> {
            String label = Library.norm(o.label());
            for (String word : words) if (!label.contains(word)) return false;
            return true;
        }).toList();
    }
    private void button(int x, int y, int width, String name, Runnable action) {
        addRenderableWidget(Button.builder(Console.t(name), b -> action.run()).bounds(x, y, width, 19).build());
    }
    @Override public void onFilesDrop(List<Path> files) {
        if (drop == null) return;
        drop.accept(files);
        onClose();
    }
    @Override public void renderBackground(GuiGraphics g) { g.fill(0, 0, width, height, 0xe51b2025); }
    @Override public void render(GuiGraphics g, int mx, int my, float dt) {
        renderBackground(g);
        super.render(g, mx, my, dt);
        int w = Math.min(490, width - 24), x = (width - w) / 2;
        g.drawString(font, title, x, 9, 0xffecdaba);
        g.drawString(font, font.plainSubstrByWidth(hint, w), x, 24, 0xffb2cec6);
        if (shown.isEmpty()) g.drawString(font, "Nothing matches \"" + query + "\"", x, 70, 0xffa3ccc4);
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { owner.stopPreview(); minecraft.setScreen(owner); }
}
