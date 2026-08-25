package com.voidclient.ui;

import com.voidclient.module.Module;
import com.voidclient.module.ModuleManager;
import com.voidclient.notification.NotificationManager;
import com.voidclient.ui.render.VoidMotion;
import com.voidclient.ui.render.VoidRender;
import com.voidclient.ui.render.VoidWidgets;
import com.voidclient.ui.sound.SoundManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * COMMAND PALETTE — VISUAL_ROADMAP §6 (P4, flagship).
 * Ctrl+K (menus) or the palette keybind (world). Fuzzy subsequence search over
 * modules, screens, presets and commands. Recents first, results cascade,
 * Enter runs, arrows move, ESC sinks. Open-to-interactive <= 420ms.
 */
public class PaletteScreen extends VoidScreen {

    private record Entry(String kind, String name, Runnable action) {}

    private static final ArrayDeque<String> RECENT = new ArrayDeque<>();
    private static final int MAX_RESULTS = 8;

    private final List<Entry> index = new ArrayList<>();
    private final List<Entry> results = new ArrayList<>();
    private final List<Integer> matchStart = new ArrayList<>();
    private String query = "";
    private int selected = 0;
    private long queryChangedAt = 0L;

    public PaletteScreen() {
        super(Text.of("Command Palette"));
    }

    @Override
    protected void init() {
        buildIndex();
        recompute();
        SoundManager.getInstance().playOpen();
    }

    private void buildIndex() {
        ModuleManager mm = ModuleManager.getInstance();
        for (Module m : mm.getModules()) {
            index.add(new Entry("MODULE", m.getName(), () -> {
                m.toggle();
                NotificationManager.getInstance().info(m.getName() + (m.isEnabled() ? " \u00a7aON" : " \u00a7cOFF"));
            }));
        }
        index.add(new Entry("GO", "Voidfall Menu", () -> client.setScreen(new VoidUI())));
        index.add(new Entry("GO", "Modules", () -> client.setScreen(new ModulesUI())));
        index.add(new Entry("GO", "Settings", () -> client.setScreen(new SettingsUI())));
        index.add(new Entry("GO", "Status", () -> client.setScreen(new StatusUI())));
        index.add(new Entry("GO", "Presets", () -> client.setScreen(new PresetsUI())));
        index.add(new Entry("GO", "Help", () -> client.setScreen(new HelpUI())));
        index.add(new Entry("GO", "Build", () -> client.setScreen(new BuildUI())));
        index.add(new Entry("GO", "Specimen Gallery", () -> client.setScreen(new FxGalleryScreen())));
        index.add(new Entry("PRESET", "PvP Loadout", () -> apply("pvp")));
        index.add(new Entry("PRESET", "Mining Loadout", () -> apply("mine")));
        index.add(new Entry("PRESET", "Farm AFK Loadout", () -> apply("farm")));
        index.add(new Entry("PRESET", "Stop All Modules", () -> mm.stopAll()));
        index.add(new Entry("CMD", "/voidfall wand", () -> chat("voidfall wand")));
        index.add(new Entry("CMD", "/voidfall quality", () -> chat("voidfall quality")));
        index.add(new Entry("CMD", "/voidfall fx", () ->
            client.setScreen(new FxGalleryScreen())));
    }

    private void apply(String p) {
        ModuleManager mm = ModuleManager.getInstance();
        switch (p) {
            case "pvp" -> { mm.enableModule("Auto Totem"); mm.enableModule("Auto Eat");
                mm.enableModule("Auto Shield"); mm.enableModule("Reach"); }
            case "mine" -> { mm.enableModule("Auto Miner"); mm.enableModule("Vein Miner");
                mm.enableModule("Auto Smelt"); mm.enableModule("Deposit"); }
            case "farm" -> { mm.enableModule("Auto Fish"); mm.enableModule("Auto Eat"); }
        }
    }

    private void chat(String cmd) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null) mc.player.networkHandler.sendChatCommand(cmd);
    }

    // ==================== fuzzy match (§6) ====================

    private static int score(String q, String target) {
        String ql = q.toLowerCase(), tl = target.toLowerCase();
        if (tl.equals(ql)) return 200;
        if (tl.startsWith(ql)) return 100 - tl.length() / 4;
        int wordIdx = -1;
        for (String w : tl.split(" ")) {
            int at = 0;
            if (w.startsWith(ql)) { wordIdx = tl.indexOf(w); break; }
            at += w.length() + 1;
        }
        if (wordIdx >= 0) return 70 - wordIdx / 2;
        int qi = 0, s = 0, last = -2;
        for (int i = 0; i < tl.length() && qi < ql.length(); i++) {
            if (tl.charAt(i) == ql.charAt(qi)) {
                s += (i == last + 1) ? 8 : 5;
                if (i == 0 || tl.charAt(i - 1) == ' ') s += 6;
                last = i;
                qi++;
            }
        }
        if (qi < ql.length()) return -1;
        return Math.max(1, s - tl.length() / 4);
    }

    private void recompute() {
        results.clear();
        matchStart.clear();
        queryChangedAt = System.currentTimeMillis();
        VoidMotion.restart("pal:res");
        if (query.isEmpty()) {
            for (String r : RECENT) {
                for (Entry e : index) {
                    if (e.name().equals(r) && results.size() < MAX_RESULTS) {
                        results.add(e);
                        matchStart.add(-1);
                    }
                }
            }
            for (Entry e : index) {
                if (results.size() >= MAX_RESULTS) break;
                if (!results.contains(e)) { results.add(e); matchStart.add(-1); }
            }
        } else {
            List<int[]> scored = new ArrayList<>();
            for (int i = 0; i < index.size(); i++) {
                int s = score(query, index.get(i).name());
                if (RECENT.contains(index.get(i).name())) s = (int) (s * 1.2f);
                if (s > 0) scored.add(new int[]{s, i});
            }
            scored.sort((a, b) -> b[0] - a[0]);
            for (int k = 0; k < Math.min(MAX_RESULTS, scored.size()); k++) {
                Entry e = index.get(scored.get(k)[1]);
                results.add(e);
                int at = e.name().toLowerCase().indexOf(query.toLowerCase());
                matchStart.add(at);
            }
        }
        selected = 0;
    }

    private void run(Entry e) {
        SoundManager.getInstance().playClick();
        RECENT.remove(e.name());
        RECENT.addFirst(e.name());
        while (RECENT.size() > 5) RECENT.removeLast();
        client.setScreen(null);
        e.action().run();
    }

    // ==================== render ====================

    @Override
    protected void renderContent(DrawContext ctx, int mouseX, int mouseY, float delta) {
        TextRenderer tr = this.textRenderer;
        long now = System.currentTimeMillis();

        float open = VoidWidgets.modal("palette", ctx, width / 2, 96, 360, 46 + MAX_RESULTS * 20, true);
        if (open <= 0.01f) return;
        int dy = VoidWidgets.modalOffset("palette");
        int px = width / 2 - 180;
        int py = 96 - 23 + dy;

        // input row
        boolean caret = (now / 530L) % 2 == 0;
        ctx.drawTextWithShadow(tr, "\u00a7b> " + query + (caret ? "_" : " "), px + 10, py + 8, VoidRender.TEXT);
        VoidRender.hairlineH(ctx, px + 8, py + 22, 360 - 16, VoidRender.LINE);
        ctx.drawTextWithShadow(tr, "\u00a77" + results.size() + " matches \u00b7 \u2191\u2193 select \u00b7 enter run \u00b7 esc sink",
            px + 360 - 10 - tr.getWidth(results.size() + " matches \u00b7 \u2191\u2193 select \u00b7 enter run \u00b7 esc sink"),
            py + 8, VoidRender.TEXT_3);

        // results — cascade on query change
        int ry = py + 30;
        for (int i = 0; i < results.size(); i++) {
            Entry e = results.get(i);
            long delay = VoidMotion.staggerDelay(i) / 2;
            float op = VoidMotion.progress("pal:res", delay, 150L);
            if (op <= 0f) { ry += 20; continue; }
            boolean sel = i == selected;
            int a = (int) (255 * op);
            if (sel) {
                ctx.fill(px + 6, ry, px + 360 - 6, ry + 18, VoidRender.withAlpha(VoidRender.ACCENT, (int) (36 * op)));
                ctx.fill(px + 4, ry, px + 6, ry + 18, VoidRender.withAlpha(VoidRender.ACCENT, (int) (255 * op)));
            }
            // name with match highlight (M07 rules)
            String name = e.name();
            int nx = px + 14;
            int at = matchStart.get(i);
            if (at >= 0 && !query.isEmpty()) {
                String pre = name.substring(0, at);
                String mid = name.substring(at, Math.min(name.length(), at + query.length()));
                ctx.fill(nx + tr.getWidth(pre), ry + 4, nx + tr.getWidth(pre) + tr.getWidth(mid), ry + 13,
                    VoidRender.withAlpha(VoidRender.ACCENT, (int) (51 * op)));
                ctx.drawTextWithShadow(tr, pre, nx, ry + 5, VoidRender.withAlpha(VoidRender.TEXT, a));
                ctx.drawTextWithShadow(tr, mid, nx + tr.getWidth(pre), ry + 5,
                    VoidRender.withAlpha(VoidRender.ACCENT, a));
                ctx.drawTextWithShadow(tr, name.substring(Math.min(name.length(), at + query.length())),
                    nx + tr.getWidth(pre) + tr.getWidth(mid), ry + 5, VoidRender.withAlpha(VoidRender.TEXT, a));
            } else {
                ctx.drawTextWithShadow(tr, name, nx, ry + 5, VoidRender.withAlpha(VoidRender.TEXT, a));
            }
            // kind chip
            String chip = "[" + e.kind() + "]";
            int cc = switch (e.kind()) {
                case "MODULE" -> VoidRender.OK;
                case "GO" -> VoidRender.INFO;
                case "PRESET" -> VoidRender.ACCENT;
                default -> VoidRender.TEXT_3;
            };
            ctx.drawTextWithShadow(tr, chip, px + 360 - 10 - tr.getWidth(chip), ry + 5,
                VoidRender.withAlpha(cc, a));
            ry += 20;
        }
        if (results.isEmpty()) {
            ctx.drawCenteredTextWithShadow(tr, "\u00a77no signal", px + 180, py + 36, VoidRender.TEXT_3);
        }
    }

    // ==================== input ====================

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (chr >= 32 && chr < 127) {
            query += chr;
            recompute();
            return true;
        }
        return super.charTyped(chr, modifiers);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !query.isEmpty()) {
            query = query.substring(0, query.length() - 1);
            recompute();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_DOWN) { selected = Math.min(results.size() - 1, selected + 1); return true; }
        if (keyCode == GLFW.GLFW_KEY_UP)   { selected = Math.max(0, selected - 1); return true; }
        if (keyCode == GLFW.GLFW_KEY_ENTER && selected < results.size()) {
            run(results.get(selected));
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_K && (modifiers & GLFW.GLFW_MOD_CONTROL) != 0) {
            client.setScreen(null);   // Ctrl+K toggles the palette closed
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int ry = 96 - 23 + 30 + VoidWidgets.modalOffset("palette");
            for (int i = 0; i < results.size(); i++) {
                if (mouseY >= ry && mouseY <= ry + 18 && mouseX >= width / 2 - 180 && mouseX <= width / 2 + 180) {
                    run(results.get(i));
                    return true;
                }
                ry += 20;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean shouldPause() { return false; }
}
