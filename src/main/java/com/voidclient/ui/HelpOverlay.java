package com.voidclient.ui;

import com.voidclient.core.HotkeyManager;
import com.voidclient.module.ModuleManager;
import com.voidclient.ui.render.VoidRender;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * OBSIDIAN_HAND Wave 4 (FORK) — searchable F1-replacement.
 *
 * <p>Type into the search box to filter across three sources:</p>
 * <ul>
 *   <li>Keybinds (from {@link HotkeyManager#getBindings()})</li>
 *   <li>Commands (the static list below; mirrors the actual
 *       {@code /voidfall} tree)</li>
 *   <li>Module names (from {@link ModuleManager#getModuleNames()})</li>
 * </ul>
 *
 * <p>Replaced the static KeybindHelpScreen (deleted in SILK_LACQUER Wave 2:
 * the F1 help surface since OBSIDIAN_HAND Wave 4).</p>
 */
public class HelpOverlay extends VoidScreen {

    private static final int PANEL_W = 460;
    private static final int PANEL_H = 340;
    private static final int PADDING = 14;
    private static final int SEARCH_H = 20;
    private static final int ROW_H = 16;

    private final List<Entry> allEntries = new ArrayList<>();
    private String query = "";
    private int scroll;

    public HelpOverlay() {
        super(Text.of("Help"));
        rebuildIndex();
    }

    /** OBSIDIAN_HAND Wave 4 (FORK): pre-fill the search box (used by /voidfall help search). */
    public void setSearchQuery(String q) {
        this.query = q == null ? "" : q;
        this.scroll = 0;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    private void rebuildIndex() {
        allEntries.clear();
        // 1. Keybinds
        Map<String, Integer> bindings = HotkeyManager.getInstance().getBindings();
        for (var e : bindings.entrySet()) {
            String key = HotkeyManager.keyCodeToName(e.getValue());
            allEntries.add(new Entry("key", e.getKey(), key));
        }
        // 2. Commands — static list mirroring the /voidfall tree.
        addCmd("ai on|off|cancel|status|ask|models|doctor", "AI orchestrator");
        addCmd("browser open|close|navigate", "In-game browser");
        addCmd("blueprint status|cancel", "Blueprint placer");
        addCmd("stop", "Stop all modules (BEACON confirms)");
        addCmd("preset <name>", "Apply a module preset (BEACON confirms)");
        addCmd("enable <module>", "Enable a module");
        addCmd("disable <module>", "Disable a module");
        addCmd("list [query]", "List modules");
        addCmd("trigger add|remove|list", "Conditional triggers");
        addCmd("wand", "Spawn the Voidfall Wand");
        addCmd("hud", "Open HUD editor");
        addCmd("config import|export <file>", "Config backup/restore");
        addCmd("doctor", "System health check");
        addCmd("tour", "Replay the first-time tour");
        addCmd("help search <query>", "This help (search)");
        // 3. Modules — just names; descriptions would be too much for a filter
        for (String name : ModuleManager.getInstance().getModuleNames()) {
            allEntries.add(new Entry("module", name, ModuleManager.getInstance()
                .getModule(name) == null ? "" : ""));
        }
    }

    private void addCmd(String cmd, String desc) {
        allEntries.add(new Entry("cmd", cmd, desc));
    }

    private List<Entry> filtered() {
        if (query.isBlank()) return allEntries;
        String q = query.toLowerCase(Locale.ROOT);
        List<Entry> out = new ArrayList<>();
        for (Entry e : allEntries) {
            if (e.title.toLowerCase(Locale.ROOT).contains(q)
                || e.detail.toLowerCase(Locale.ROOT).contains(q)
                || e.kind.toLowerCase(Locale.ROOT).contains(q)) {
                out.add(e);
            }
        }
        return out;
    }

    @Override
    protected void renderContent(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, this.width, this.height, 0xAA000000);

        int x = (this.width - PANEL_W) / 2;
        int y = (this.height - PANEL_H) / 2;
        VoidRender.softPanel(ctx, x, y, PANEL_W, PANEL_H, 10,
            VoidRender.withAlpha(VoidRender.SURFACE, 240),
            VoidRender.mix(VoidRender.LINE, VoidRender.ACCENT, 0.30f));
        VoidRender.softFocusRing(ctx, x - 1, y - 1, PANEL_W + 2, PANEL_H + 2, 11,
            VoidRender.ACCENT, 0.85f);

        // Title
        ctx.drawTextWithShadow(textRenderer, "§l§bVOIDFALL HELP",
            x + PADDING, y + 8, VoidRender.TEXT);
        ctx.drawTextWithShadow(textRenderer, "§7ESC to close · " + filtered().size() + " of " + allEntries.size(),
            x + PANEL_W - PADDING - textRenderer.getWidth("§7ESC to close · " + filtered().size() + " of " + allEntries.size()),
            y + 10, VoidRender.TEXT_3);

        // Search box
        int sbX = x + PADDING;
        int sbY = y + 32;
        int sbW = PANEL_W - PADDING * 2;
        VoidRender.softPanel(ctx, sbX, sbY, sbW, SEARCH_H, 4,
            VoidRender.SURFACE_2, VoidRender.LINE);
        ctx.drawTextWithShadow(textRenderer, Text.of(query.isEmpty() ? "\u00a77type to filter..." : "\u00a7f" + query),
            sbX + 6, sbY + 6, query.isEmpty() ? VoidRender.TEXT_3 : VoidRender.TEXT);
        // Caret
        if (((System.currentTimeMillis() / 500L) % 2 == 0)) {
            int caretX = sbX + 6 + textRenderer.getWidth(query);
            ctx.fill(caretX, sbY + 4, caretX + 1, sbY + SEARCH_H - 4, VoidRender.ACCENT);
        }

        // Results
        int resY = sbY + SEARCH_H + 8;
        int resH = PANEL_H - (resY - y) - PADDING;
        var entries = filtered();
        int maxRows = resH / ROW_H;
        int maxScroll = Math.max(0, entries.size() - maxRows);
        scroll = Math.max(0, Math.min(scroll, maxScroll));

        for (int i = 0; i < maxRows && i + scroll < entries.size(); i++) {
            Entry e = entries.get(i + scroll);
            int ry = resY + i * ROW_H;
            // Alternating row tint
            if (i % 2 == 0) {
                ctx.fill(x + PADDING, ry, x + PANEL_W - PADDING, ry + ROW_H - 1,
                    VoidRender.withAlpha(VoidRender.BG, 90));
            }
            // Kind chip
            String kind = "[" + e.kind + "]";
            int kindColor = switch (e.kind) {
                case "key"    -> VoidRender.ACCENT;
                case "cmd"    -> VoidRender.INFO;
                case "module" -> VoidRender.WARN;
                default       -> VoidRender.TEXT_3;
            };
            ctx.drawTextWithShadow(textRenderer, Text.of("\u00a77" + kind),
                x + PADDING + 4, ry + 4, kindColor);
            // Title
            ctx.drawTextWithShadow(textRenderer, Text.of("\u00a7f" + e.title),
                x + PADDING + 70, ry + 4, VoidRender.TEXT);
            // Detail (right-aligned)
            if (e.detail != null && !e.detail.isEmpty()) {
                int dw = textRenderer.getWidth(e.detail);
                ctx.drawTextWithShadow(textRenderer, Text.of("\u00a77" + e.detail),
                    x + PANEL_W - PADDING - 4 - dw, ry + 4, VoidRender.TEXT_2);
            }
        }

        // Scroll hint
        if (entries.size() > maxRows) {
            String hint = (scroll + 1) + "-" + Math.min(entries.size(), scroll + maxRows) + " / " + entries.size();
            ctx.drawTextWithShadow(textRenderer, Text.of("\u00a77" + hint),
                x + PANEL_W - PADDING - textRenderer.getWidth(hint),
                y + PANEL_H - 14, VoidRender.TEXT_3);
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256 /* ESC */) {
            close();
            return true;
        }
        if (keyCode == 259 /* BACKSPACE */) {
            if (!query.isEmpty()) query = query.substring(0, query.length() - 1);
            scroll = 0;
            return true;
        }
        if (keyCode == 262 /* RIGHT */ || keyCode == 335 /* KP_ENTER */ || keyCode == 257 /* ENTER */) {
            // Page down
            scroll += 5;
            softClick();
            return true;
        }
        if (keyCode == 263 /* LEFT */) {
            scroll -= 5;
            softClick();
            return true;
        }
        if (keyCode == 264 /* DOWN */) {
            scroll++;
            softClick();
            return true;
        }
        if (keyCode == 265 /* UP */) {
            scroll--;
            softClick();
            return true;
        }
        return false;
    }

    /** SILK_LACQUER Wave 3 (VOICE): keyboard navigation clicks too —
     *  the hover-bus blip (45% volume) per the ECHO H11 rule. */
    private static void softClick() {
        try {
            com.voidclient.ui.sound.SoundManager.getInstance().playHover(1.4f);
        } catch (Throwable ignored) {}
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (chr >= ' ' && chr < 127) {
            query += chr;
            scroll = 0;
            return true;
        }
        return false;
    }

    private record Entry(String kind, String title, String detail) {}
}