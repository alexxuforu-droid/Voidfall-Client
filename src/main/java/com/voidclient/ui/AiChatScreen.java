package com.voidclient.ui;

import com.voidclient.VoidClientMod;
import com.voidclient.ai.AiOrchestrator;
import com.voidclient.ui.render.VoidRender;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * In-HUD AI chat overlay. Toggle with the `aiChatKey` (default `;`).
 * Renders a panel with scrolling message history and a text input at the
 * bottom. Messages typed here are forwarded to {@link AiOrchestrator#onChatMessage}.
 *
 * The overlay is a {@link Screen} subclass so it gets keyboard focus and
 * input handling for free — but it draws over the HUD rather than dimming
 * the world, so the player can still see their character.
 */
public class AiChatScreen extends Screen {

    private static final int PANEL_W = 420;
    private static final int PANEL_H = 280;
    private static final int HISTORY_LINES = 12;
    private static final int INPUT_HEIGHT = 22;
    private static final int PADDING = 10;

    private final Deque<String> history = new ArrayDeque<>();
    /** Previous commands the user typed, for Up/Down recall. */
    private final List<String> commandHistory = new ArrayList<>();
    private int commandHistoryIndex = -1;
    /** Saved draft when the user starts scrolling through commandHistory. */
    private String savedDraft = null;

    private String inputBuffer = "";
    private int cursorPos = 0;
    private long cursorBlinkStart = System.currentTimeMillis();
    private float scrollOffset = 0f;

    /** Max command history entries. */
    private static final int MAX_COMMAND_HISTORY = 50;

    public AiChatScreen() {
        super(Text.of(com.voidclient.i18n.LanguageManager.t("aichat.title")));
    }

    @Override
    public boolean shouldPause() {
        return false;  // don't pause the game
    }

    @Override
    protected void init() {
        super.init();
        // Load persisted history (best-effort)
        loadHistoryFromDisk();
        // Seed with a greeting if history is empty
        if (history.isEmpty()) {
            AiOrchestrator orch = AiOrchestrator.getInstance();
            if (orch.isEnabled()) {
                // P5.3: routed through LanguageManager.
                addHistory("\u00a7b[Voidfall] \u00a7f" + com.voidclient.i18n.LanguageManager.t("aichat.ready"));
            } else {
                addHistory("\u00a7c[Voidfall] \u00a7f" + com.voidclient.i18n.LanguageManager.t("aichat.disabled"));
            }
        }
    }

    /** Add a line to the visible history. Called by the orchestrator via chat injection. */
    public void addHistory(String line) {
        history.addLast(line);
        while (history.size() > 200) history.removeFirst();
        scrollOffset = 0f;  // auto-scroll to bottom
        saveHistoryToDisk();
    }

    // ==================== P2.6: streaming typewriter ====================

    /** The in-flight streamed reply (null when idle). */
    private volatile String streamingReply = null;
    /** Guard so only one stream runs at a time. */
    private volatile boolean streamingBusy = false;

    /**
     * P2.6: stream a raw ask (not the orchestrator's action pipeline — this
     * is the conversational path). Chunks append live to a streaming line
     * rendered above the input; on completion the line is committed to
     * history. Non-stream fallback commits in one piece.
     */
    private void streamAsk(String message) {
        if (streamingBusy) return;
        streamingBusy = true;
        streamingReply = "";
        var bridge = com.voidclient.ai.LLMBridge.getInstance();
        String prompt = "You are Voidfall, the AI co-pilot in a Minecraft client. "
            + "Answer briefly. If the player asks for an action, reply with one JSON object "
            + "using the documented action schema instead of prose.\n\nPlayer: " + message;
        bridge.queryStreaming(prompt, chunk -> {
            // Called on the bridge worker thread — copy under the volatile write.
            streamingReply = (streamingReply == null ? "" : streamingReply) + chunk;
        }).whenComplete((full, err) -> {
            String text = err != null ? null : full;
            streamingBusy = false;
            String finalText = (text == null || text.isBlank())
                ? (streamingReply == null ? "" : streamingReply) : text;
            streamingReply = null;
            if (!finalText.isBlank()) {
                MinecraftClient.getInstance().execute(() ->
                    addHistory("\u00a7b[Voidfall] \u00a7f" + finalText.strip()));
            }
        });
    }

    /** P2.6: expose whether a stream is in flight (render shows the caret). */
    public boolean isStreaming() {
        return streamingReply != null || streamingBusy;
    }

    /** Clear the entire chat history (used by /clear command). */
    public void clearHistory() {
        history.clear();
        saveHistoryToDisk();
    }

    private Path historyPath() {
        return FabricLoader.getInstance().getConfigDir()
            .resolve("voidclient/ai_chat_history.txt");
    }

    private void saveHistoryToDisk() {
        try {
            Path p = historyPath();
            Files.createDirectories(p.getParent());
            Files.write(p, history);
        } catch (IOException e) {
            VoidClientMod.LOGGER.debug("[AiChatScreen] save history failed: " + e.getMessage());
        }
    }

    private void loadHistoryFromDisk() {
        try {
            Path p = historyPath();
            if (Files.exists(p)) {
                history.clear();
                for (String line : Files.readAllLines(p)) {
                    if (line != null && !line.isEmpty()) history.addLast(line);
                    if (history.size() >= 200) break;
                }
            }
        } catch (IOException e) {
            VoidClientMod.LOGGER.debug("[AiChatScreen] load history failed: " + e.getMessage());
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256) {  // GLFW_KEY_ESCAPE
            close();
            return true;
        }
        if (keyCode == 257 || keyCode == 335) {  // ENTER / KP_ENTER
            // Shift+Enter inserts newline; plain Enter sends
            if ((modifiers & org.lwjgl.glfw.GLFW.GLFW_MOD_SHIFT) != 0) {
                inputBuffer = inputBuffer.substring(0, cursorPos) + "\n" +
                    (cursorPos < inputBuffer.length() ? inputBuffer.substring(cursorPos) : "");
                cursorPos++;
                cursorBlinkStart = System.currentTimeMillis();
                return true;
            }
            sendInput();
            return true;
        }
        if (keyCode == 259) {  // BACKSPACE
            if (cursorPos > 0) {
                inputBuffer = inputBuffer.substring(0, cursorPos - 1) +
                    (cursorPos < inputBuffer.length() ? inputBuffer.substring(cursorPos) : "");
                cursorPos--;
            }
            return true;
        }
        if (keyCode == 261) {  // DELETE
            if (cursorPos < inputBuffer.length()) {
                inputBuffer = inputBuffer.substring(0, cursorPos) +
                    (cursorPos + 1 < inputBuffer.length() ? inputBuffer.substring(cursorPos + 1) : "");
            }
            return true;
        }
        if (keyCode == 262) {  // RIGHT
            if (cursorPos < inputBuffer.length()) cursorPos++;
            return true;
        }
        if (keyCode == 263) {  // LEFT
            if (cursorPos > 0) cursorPos--;
            return true;
        }
        if (keyCode == 268) {  // HOME
            cursorPos = 0;
            return true;
        }
        if (keyCode == 269) {  // END
            cursorPos = inputBuffer.length();
            return true;
        }
        if (keyCode == 265) {  // UP — recall previous command (or scroll if none)
            if (recallPreviousCommand()) return true;
            scrollOffset = Math.max(0f, scrollOffset - 1f);
            return true;
        }
        if (keyCode == 264) {  // DOWN — recall next command (or scroll if none)
            if (recallNextCommand()) return true;
            scrollOffset = Math.min(getMaxScroll(), scrollOffset + 1f);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        // Allow printable ASCII + newline (Shift+Enter already handled in keyPressed)
        if ((chr >= 32 && chr < 127) || chr == '\n') {
            inputBuffer = inputBuffer.substring(0, cursorPos) + chr +
                (cursorPos < inputBuffer.length() ? inputBuffer.substring(cursorPos) : "");
            cursorPos++;
            cursorBlinkStart = System.currentTimeMillis();
            return true;
        }
        return super.charTyped(chr, modifiers);
    }

    private void sendInput() {
        String msg = inputBuffer.trim();
        if (msg.isEmpty()) return;
        // Handle built-in commands
        if (msg.equalsIgnoreCase("/clear") || msg.equalsIgnoreCase("clear")) {
            clearHistory();
            addHistory("\u00a77[Voidfall] \u00a7fHistory cleared.");
            inputBuffer = "";
            cursorPos = 0;
            return;
        }
        if (msg.equalsIgnoreCase("/errors") || msg.equalsIgnoreCase("/error")) {
            java.util.List<String> errs = com.voidclient.notification.NotificationManager.getInstance().getLastErrors(10);
            if (errs.isEmpty()) {
                addHistory("\u00a77[Voidfall] \u00a7fNo recent errors.");
            } else {
                addHistory("\u00a77[Voidfall] \u00a7fLast " + errs.size() + " error(s):");
                for (int i = 0; i < errs.size(); i++) {
                    addHistory("\u00a7c  " + (i + 1) + ". " + errs.get(i));
                }
            }
            inputBuffer = "";
            cursorPos = 0;
            return;
        }
        addHistory("\u00a77> \u00a7f" + msg);
        // Track in command history (skip duplicates of the last entry)
        if (commandHistory.isEmpty() || !commandHistory.get(commandHistory.size() - 1).equals(msg)) {
            commandHistory.add(msg);
            if (commandHistory.size() > MAX_COMMAND_HISTORY) {
                commandHistory.remove(0);
            }
        }
        commandHistoryIndex = -1;
        savedDraft = null;
        // P2.6: "?" prefix streams a conversational answer (typewriter);
        // everything else goes to the orchestrator's action pipeline.
        if (msg.startsWith("?") && AiOrchestrator.getInstance().isEnabled()) {
            streamAsk(msg.substring(1).trim());
        } else {
            AiOrchestrator.getInstance().onChatMessage(msg);
        }
        inputBuffer = "";
        cursorPos = 0;
    }

    /** Up-arrow: recall the previous command (most recent first). */
    private boolean recallPreviousCommand() {
        if (commandHistory.isEmpty()) return false;
        // First time pressing Up: save current draft
        if (commandHistoryIndex == -1) {
            savedDraft = inputBuffer;
            commandHistoryIndex = commandHistory.size();
        }
        if (commandHistoryIndex > 0) {
            commandHistoryIndex--;
            inputBuffer = commandHistory.get(commandHistoryIndex);
            cursorPos = inputBuffer.length();
            cursorBlinkStart = System.currentTimeMillis();
            return true;
        }
        return false;
    }

    /** Down-arrow: recall the next command, or restore saved draft at the end. */
    private boolean recallNextCommand() {
        if (commandHistory.isEmpty() || commandHistoryIndex == -1) return false;
        if (commandHistoryIndex < commandHistory.size() - 1) {
            commandHistoryIndex++;
            inputBuffer = commandHistory.get(commandHistoryIndex);
            cursorPos = inputBuffer.length();
        } else {
            // Past the end: restore draft
            commandHistoryIndex = -1;
            inputBuffer = savedDraft != null ? savedDraft : "";
            cursorPos = inputBuffer.length();
            savedDraft = null;
        }
        cursorBlinkStart = System.currentTimeMillis();
        return true;
    }

    private float getMaxScroll() {
        return Math.max(0f, history.size() - HISTORY_LINES);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        // Don't call super.render — we want the world visible behind us, no dim
        renderPanel(context, mouseX, mouseY);
    }

    private void renderPanel(DrawContext context, int mouseX, int mouseY) {
        MinecraftClient mc = MinecraftClient.getInstance();
        TextRenderer tr = mc.textRenderer;

        int x = (this.width - PANEL_W) / 2;
        int y = (this.height - PANEL_H) / 2;

        // Soft void panel background
        VoidRender.softPanel(context, x, y, PANEL_W, PANEL_H, 10,
            VoidRender.withAlpha(VoidRender.SURFACE, 235),
            VoidRender.mix(VoidRender.LINE, VoidRender.ACCENT, 0.30f));
        VoidRender.softFocusRing(context, x - 1, y - 1, PANEL_W + 2, PANEL_H + 2, 11,
            VoidRender.ACCENT, 1.0f);

        // Header (with state indicator dot)
        AiOrchestrator orch = AiOrchestrator.getInstance();
        String status = orch.isEnabled() ? "\u00a7aON" : "\u00a7cOFF";
        String stateLabel = orch.getCurrentState().name();
        int statusColor = orch.isEnabled() ? VoidRender.OK : VoidRender.ERROR;
        // Animated state dot
        float pulse = (System.currentTimeMillis() % 1000L) / 1000f;
        boolean isBusy = orch.getCurrentState() != com.voidclient.ai.AiOrchestrator.State.IDLE
                      && orch.getCurrentState() != com.voidclient.ai.AiOrchestrator.State.CLARIFYING;
        if (isBusy) {
            int dotAlpha = (int) (180 + 75 * Math.sin(pulse * Math.PI * 2));
            VoidRender.softFill(context, x + PANEL_W - PADDING - 8, y + 10, 6, 6, 3,
                VoidRender.withAlpha(statusColor, dotAlpha));
        }
        String title = "\u00a7lVOIDFALL AI  \u00a77|  " + status + "  \u00a77|  \u00a7b" + stateLabel;
        context.drawTextWithShadow(tr, title, x + PADDING, y + 8, VoidRender.TEXT);

        // Hint (P5.3: routed through LanguageManager)
        context.drawTextWithShadow(tr, com.voidclient.i18n.LanguageManager.t("aichat.hint"),
            x + PADDING, y + 20, VoidRender.TEXT_3);

        // History area
        int histY = y + 36;
        int histH = PANEL_H - 36 - INPUT_HEIGHT - PADDING;
        // Soft inner panel for history
        VoidRender.softFill(context, x + PADDING, histY, PANEL_W - PADDING * 2, histH, 6,
            VoidRender.withAlpha(VoidRender.BG, 200));

        // P2.6: the in-flight streaming reply renders as the last line with
        // a typing caret — the typewriter effect. Committed to history on done.
        String streaming = streamingReply;
        if (streaming != null || streamingBusy) {
            String partial = streaming == null ? "\u00a77…" : streaming;
            if ((System.currentTimeMillis() / 400) % 2 == 0) partial += "▌";
            int streamY = histY + histH - 14;
            context.drawTextWithShadow(tr, "\u00a7b[Voidfall] \u00a7f" + partial,
                x + PADDING + 4, streamY, VoidRender.TEXT);
        }

        // Render history lines (bottom-aligned, scrollable)
        String[] lines = history.toArray(new String[0]);
        int totalLines = lines.length;
        int lineH = 12;
        int maxLineWidth = PANEL_W - PADDING * 2 - 8;
        // Batch 6: word-wrap each line at maxLineWidth
        java.util.List<String> wrapped = new java.util.ArrayList<>();
        for (String line : lines) {
            if (tr.getWidth(line) <= maxLineWidth) {
                wrapped.add(line);
            } else {
                StringBuilder cur = new StringBuilder();
                for (String word : line.split(" ")) {
                    String candidate = cur.length() == 0 ? word : cur + " " + word;
                    if (tr.getWidth(candidate) > maxLineWidth && cur.length() > 0) {
                        wrapped.add(cur.toString());
                        cur = new StringBuilder(word);
                    } else {
                        cur = new StringBuilder(candidate);
                    }
                }
                if (cur.length() > 0) wrapped.add(cur.toString());
            }
        }
        String[] wrappedLines = wrapped.toArray(new String[0]);
        totalLines = wrappedLines.length;
        int firstVisible = Math.max(0, totalLines - HISTORY_LINES - (int) scrollOffset);
        int lastVisible = Math.min(totalLines, firstVisible + HISTORY_LINES);
        int drawY = histY + 4;
        for (int i = firstVisible; i < lastVisible; i++) {
            context.drawTextWithShadow(tr, wrappedLines[i], x + PADDING + 4, drawY, VoidRender.TEXT);
            drawY += lineH;
        }

        // Scroll indicator
        if (totalLines > HISTORY_LINES) {
            String scrollHint = "\u00a77" + (firstVisible + 1) + "-" + lastVisible + "/" + totalLines;
            context.drawTextWithShadow(tr, scrollHint,
                x + PANEL_W - PADDING - tr.getWidth(scrollHint),
                histY + histH - 12, VoidRender.TEXT_3);
        }

        // Input field
        int inputY = y + PANEL_H - INPUT_HEIGHT - PADDING / 2;
        VoidRender.softFill(context, x + PADDING, inputY, PANEL_W - PADDING * 2, INPUT_HEIGHT, 6,
            VoidRender.withAlpha(VoidRender.SURFACE_2, 240));
        // Prompt
        context.drawTextWithShadow(tr, "\u00a7b> \u00a7f", x + PADDING + 4, inputY + 6, VoidRender.ACCENT);

        // OBSIDIAN_HAND Wave 1 (PULSE): "⏎" keycap hint at the right end of
        // the input bar so players know Enter sends (Shift+Enter = newline).
        VoidRender.softKeycap(context, tr,
            x + PADDING + (PANEL_W - PADDING * 2) - 22, inputY + 1, "ENTER");

        // Input text with cursor (handles multi-line via scroll if needed)
        String visibleInput = inputBuffer;
        int maxInputWidth = PANEL_W - PADDING * 2 - 4 - tr.getWidth("> ") - 4;
        String renderedInput = visibleInput;
        if (tr.getWidth(visibleInput) > maxInputWidth) {
            int overshoot = tr.getWidth(visibleInput) - maxInputWidth;
            int charWidth = Math.max(1, tr.getWidth(visibleInput) / Math.max(1, visibleInput.length()));
            int skipChars = Math.min(visibleInput.length(), overshoot / charWidth + 1);
            renderedInput = visibleInput.substring(skipChars);
        }
        context.drawTextWithShadow(tr, renderedInput, x + PADDING + 4 + tr.getWidth("> "), inputY + 6, VoidRender.TEXT);

        // Blinking cursor
        boolean showCursor = ((System.currentTimeMillis() - cursorBlinkStart) / 500L) % 2 == 0;
        if (showCursor) {
            int cursorX = x + PADDING + 4 + tr.getWidth("> ") + tr.getWidth(renderedInput.substring(0, Math.min(cursorPos, renderedInput.length())));
            context.fill(cursorX, inputY + 5, cursorX + 1, inputY + INPUT_HEIGHT - 5, VoidRender.ACCENT);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // Click outside the panel closes it
        int x = (this.width - PANEL_W) / 2;
        int y = (this.height - PANEL_H) / 2;
        if (mouseX < x || mouseX > x + PANEL_W || mouseY < y || mouseY > y + PANEL_H) {
            close();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}