package com.voidclient.ai;

import com.voidclient.ui.VoidScreen;
import com.voidclient.ui.render.VoidRender;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * BLACK_MILK Feature 9 (MENTOR) — the teaching chat screen.
 *
 * <p>Same chat feel as AiChatScreen, but replies are mentor narratives
 * (plain text, actions stripped) and there is NO command dispatch —
 * typing "/enable killaura" here gets you a lesson, not an enabled
 * module.</p>
 */
public class MentorScreen extends VoidScreen {

    private static final int PADDING = 12;
    private static final int INPUT_H = 22;

    private final List<String[]> history = new ArrayList<>(); // {role, text}
    private String input = "";
    private int cursorBlinkStart;

    public MentorScreen() {
        super(Text.of("Mentor"));
        cursorBlinkStart = (int) System.currentTimeMillis();
        history.add(new String[]{"sys",
            "Mentor mode: I teach, I never act. Ask 'how do I beat the Ender Dragon?'"
                + " or 'what should I build first?'"});
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    protected void renderContent(DrawContext ctx, int mouseX, int mouseY, float delta) {
        // World visible behind; a light scrim only over the panel column.
        int panelW = 420;
        int panelX = (this.width - panelW) / 2;
        ctx.fill(panelX, 0, panelX + panelW, this.height, 0x99000000);

        var tr = this.textRenderer;
        int inputY = this.height - INPUT_H - 6;

        // Title bar
        ctx.drawTextWithShadow(tr, "\u00a7l\u00a7dMENTOR \u00a77(ask anything — I never act)",
            panelX + PADDING, 8, VoidRender.TEXT);
        ctx.drawTextWithShadow(tr, "\u00a77ESC close", panelX + panelW - PADDING - 58, 8, VoidRender.TEXT_3);
        VoidRender.hairlineH(ctx, panelX + 6, 20, panelW - 12, VoidRender.LINE);

        // History — newest at the bottom, above the input
        int y = inputY - 8;
        List<String[]> recent = new ArrayList<>();
        int count = 0;
        for (int i = history.size() - 1; i >= 0 && count < 12; i--) {
            recent.add(0, history.get(i));
            count++;
        }
        for (int i = recent.size() - 1; i >= 0; i--) {
            String[] m = recent.get(i);
            String prefix = switch (m[0]) {
                case "you" -> "\u00a7bYou: \u00a7f";
                case "sys" -> "\u00a78";
                default -> "\u00a7dMentor: \u00a7f";
            };
            int lineH = 12;
            y -= lineH;
            ctx.drawTextWithShadow(tr, prefix + m[1],
                panelX + PADDING, y, VoidRender.TEXT);
        }

        // Input bar
        VoidRender.softFill(ctx, panelX + PADDING, inputY, panelW - PADDING * 2, INPUT_H, 6,
            VoidRender.withAlpha(VoidRender.SURFACE_2, 240));
        boolean caret = ((System.currentTimeMillis() - cursorBlinkStart) / 500L) % 2 == 0;
        String shown = input + (caret ? "_" : "");
        ctx.drawTextWithShadow(tr, "\u00a7f" + shown,
            panelX + PADDING + 6, inputY + 7, VoidRender.TEXT);
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (chr >= ' ' && chr < 127) {
            if (input.length() < 200) input += chr;
            return true;
        }
        return super.charTyped(chr, modifiers);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256 /* ESC */) {
            close();
            return true;
        }
        if (keyCode == 259 /* BACKSPACE */) {
            if (!input.isEmpty()) input = input.substring(0, input.length() - 1);
            return true;
        }
        if (keyCode == 257 /* ENTER */ || keyCode == 335 /* KP_ENTER */) {
            send();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void send() {
        String q = input.trim();
        input = "";
        if (q.isEmpty()) return;
        // SILK_LACQUER Wave 3 (VOICE): sending a question clicks.
        try {
            com.voidclient.ui.sound.SoundManager.getInstance().playClick();
        } catch (Throwable ignored) {}
        history.add(new String[]{"you", q});
        // The mentor reply arrives via chat injection (sanitized); also
        // mirror it into this screen's history via the ask path.
        MentorOrchestrator.ask(q);
        history.add(new String[]{"sys", "(mentor is thinking…)"});
    }

    /** Called by MentorOrchestrator delivery to append the reply locally.
     *  SILK_LACQUER Wave 1 (WIRING): this is now the primary delivery
     *  target — it also drops the stale '(mentor is thinking…)' placeholder
     *  so the panel never sits on it forever. */
    void appendReply(String text) {
        // Remove any trailing thinking-placeholder(s).
        if (!history.isEmpty()) {
            String[] last = history.get(history.size() - 1);
            if ("sys".equals(last[0]) && last[1].contains("thinking")) {
                history.remove(history.size() - 1);
            }
        }
        // Wrap long replies at ~48 chars for the panel column.
        int wrapped = 0;
        for (String line : wrapLines(text, 48)) {
            history.add(new String[]{"mentor", line});
            wrapped++;
        }
        if (wrapped == 0) {
            history.add(new String[]{"mentor", text});
        }
    }

    private static java.util.List<String> wrapLines(String s, int width) {
        java.util.List<String> out = new java.util.ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : s.split(" ")) {
            if (cur.length() + word.length() + 1 > width && cur.length() > 0) {
                out.add(cur.toString());
                cur = new StringBuilder();
            }
            if (cur.length() > 0) cur.append(' ');
            cur.append(word);
        }
        if (cur.length() > 0) out.add(cur.toString());
        return out;
    }
}