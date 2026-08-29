package com.voidclient.ui;

import com.voidclient.preset.PresetManager;
import com.voidclient.ui.render.VoidRender;
import com.voidclient.ui.sound.SoundManager;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

public class PresetsUI extends VoidScreen {

    private PresetManager presetManager;
    private int savedMouseX, savedMouseY;

    // X04 — save/export feedback: source flashes accent for 400ms
    private long savedFlashAt = -1L;
    private String savedFlashName = null;
    private int hoveredPreset = -1;
    private List<String> presetNames;

    public PresetsUI() {
        super(Text.of("Presets"));
        presetManager = PresetManager.getInstance();
    }

    @Override
    protected void init() {
        super.init();
        refreshPresets();
    }

    private void refreshPresets() {
        presetNames = new ArrayList<>(presetManager.listPresets());
    }

        protected void renderContent(net.minecraft.client.gui.DrawContext context, int mouseX, int mouseY, float delta) {
        savedMouseX = mouseX;
        savedMouseY = mouseY;
        VoidRender.updateAnimTime(delta * 0.05f);

        VoidRender.voidBackdrop(context, this.width, this.height);
        int overlayAlpha = (int) (200 * VoidRender.getCurrent().backgroundOpacity);
        context.fill(0, 0, this.width, this.height, (overlayAlpha << 24));

        int centerX = this.width / 2;
        int hDy = com.voidclient.ui.render.VoidMotion.fallOffsetY("presets:head", 0L, 200L, 14f);
        VoidRender.drawCenteredGlowText(context, "MODULE PROFILES", centerX, 20 + hDy, VoidRender.COLOR_ACCENT, VoidRender.glowPulse());
        context.drawCenteredTextWithShadow(this.textRenderer, Text.of("\u00a77Save and load module combinations"), centerX, 38 + hDy, VoidRender.COLOR_TEXT_SECONDARY);

        // Save current button
        int saveBtnWidth = 150;
        int saveBtnX = centerX - saveBtnWidth / 2;
        int saveBtnY = 55;
        boolean saveHover = mouseX >= saveBtnX && mouseX <= saveBtnX + saveBtnWidth && mouseY >= saveBtnY && mouseY <= saveBtnY + 25;
        boolean flashing = savedFlashAt > 0 && System.currentTimeMillis() - savedFlashAt < 400L;
        int saveBg = flashing ? VoidRender.ACCENT : saveHover ? VoidRender.COLOR_SUCCESS : VoidRender.COLOR_SURFACE;
        VoidRender.drawRoundedRectWithBorder(context, saveBtnX, saveBtnY, saveBtnWidth, 25, 6, saveBg, flashing ? VoidRender.ACCENT_HI : VoidRender.COLOR_SUCCESS);
        context.drawCenteredTextWithShadow(this.textRenderer,
            Text.of(flashing ? "\u00a7bSAVED \u00a77" + savedFlashName : "\u00a7a+ Save Current"),
            centerX, saveBtnY + 8, VoidRender.COLOR_TEXT);

        // Preset list
        int listY = 90;
        int listWidth = this.width - 60;
        int itemHeight = 35;

        // Header
        VoidRender.drawRoundedRectWithBorder(context, 30, listY, listWidth, 25, 6, VoidRender.COLOR_ACCENT, VoidRender.COLOR_ACCENT);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.of("\u00a70\u00a7lSaved Profiles (" + presetNames.size() + ")"), centerX, listY + 7, VoidRender.COLOR_TEXT);

        hoveredPreset = -1;
        int py = listY + 30;

        if (presetNames.isEmpty()) {
            context.drawCenteredTextWithShadow(this.textRenderer, Text.of("\u00a77No saved profiles yet"), centerX, py + 20, VoidRender.COLOR_TEXT_SECONDARY);
            context.drawCenteredTextWithShadow(this.textRenderer, Text.of("\u00a77Click \"Save Current\" to create one"), centerX, py + 35, VoidRender.COLOR_TEXT_SECONDARY);
        }

        for (int i = 0; i < presetNames.size(); i++) {
            String name = presetNames.get(i);
            if (py + itemHeight > this.height - 50) break;

            boolean hover = mouseX >= 30 && mouseX <= 30 + listWidth && mouseY >= py && mouseY <= py + itemHeight;
            if (hover) hoveredPreset = i;

            int bg = hover ? VoidRender.COLOR_HOVER : VoidRender.COLOR_SURFACE;
            int border = hover ? VoidRender.COLOR_ACCENT : VoidRender.COLOR_BORDER;
            VoidRender.drawRoundedRectWithBorder(context, 30, py, listWidth, itemHeight, 6, bg, border);

            // Name
            context.drawTextWithShadow(this.textRenderer, Text.of("\u00a7f" + name), 45, py + 5, VoidRender.COLOR_TEXT);

            // Status
            context.drawTextWithShadow(this.textRenderer, Text.of("\u00a77Profile"), 45, py + 18, VoidRender.COLOR_TEXT_SECONDARY);

            // Load button
            int loadBtnX = 30 + listWidth - 70;
            boolean loadHover = mouseX >= loadBtnX && mouseX <= loadBtnX + 60 && mouseY >= py + 5 && mouseY <= py + 28;
            int loadBg = loadHover ? VoidRender.COLOR_ACCENT : VoidRender.COLOR_SURFACE;
            VoidRender.drawRoundedRectWithBorder(context, loadBtnX, py + 5, 60, 22, 4, loadBg, VoidRender.COLOR_ACCENT);
            context.drawCenteredTextWithShadow(this.textRenderer, Text.of("\u00a7aLoad"), loadBtnX + 30, py + 10, VoidRender.COLOR_TEXT);

            py += itemHeight + 5;
        }

        // Back button + KV07 + chamfer
        int btnY = this.height - 40;
        boolean backHover = mouseX >= 10 && mouseX <= 70 && mouseY >= btnY && mouseY <= btnY + 25;
        int backBg = backHover ? VoidRender.COLOR_HOVER : VoidRender.COLOR_SURFACE;
        VoidRender.chamferPanel(context, 10, btnY, 60, 25, 5, backBg, VoidRender.LINE);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.of("\u00a7c\u2190 Back"), 40, btnY + 8, VoidRender.COLOR_TEXT);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.of("\u00a77[ENTER] confirm \u00b7 [ESC] sink"), centerX, btnY + 28, VoidRender.TEXT_3);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int btnY = this.height - 40;

            // Back button
            if (mouseX >= 10 && mouseX <= 70 && mouseY >= btnY && mouseY <= btnY + 25) {
                SoundManager.getInstance().playClick();
                close();
                client.setScreen(new VoidUI());
                return true;
            }

            // Save current button
            int centerX = this.width / 2;
            int saveBtnWidth = 150;
            int saveBtnX = centerX - saveBtnWidth / 2;
            if (mouseX >= saveBtnX && mouseX <= saveBtnX + saveBtnWidth && mouseY >= 55 && mouseY <= 80) {
                // Save current state
                String profileName = "Profile " + (presetNames.size() + 1);
                if (!presetManager.savePreset(profileName)) {
                    SoundManager.getInstance().playError();
                    if (client.player != null) {
                        client.player.sendMessage(Text.of("\u00a7c[Void] Could not save profile: " + profileName), false);
                    }
                    return true;
                }
                SoundManager.getInstance().playSuccess();
                savedFlashAt = System.currentTimeMillis();   // X04
                savedFlashName = profileName;
                refreshPresets();

                if (client.player != null) {
                    client.player.sendMessage(Text.of("\u00a7a[Void] Profile saved: " + profileName), false);
                }
                return true;
            }

            // Load preset button
            int listY = 90 + 30;
            int itemHeight = 35;
            for (int i = 0; i < presetNames.size(); i++) {
                int py = listY + i * (itemHeight + 5);
                int listWidth = this.width - 60;
                int loadBtnX = 30 + listWidth - 70;

                if (mouseX >= loadBtnX && mouseX <= loadBtnX + 60 && mouseY >= py + 5 && mouseY <= py + 28) {
                    SoundManager.getInstance().playClick();
                    boolean loaded = presetManager.loadPreset(presetNames.get(i));
                    if (client.player != null) {
                        client.player.sendMessage(Text.of((loaded ? "\u00a7a[Void] Profile loaded: " : "\u00a7c[Void] Could not load profile: ") + presetNames.get(i)), false);
                    }
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean shouldPause() { return false; }
}
