package com.voidclient.ui;

import com.voidclient.config.VoidConfig;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleManager;
import com.voidclient.module.ModuleSetting;
import com.voidclient.ui.render.VoidRender;
import com.voidclient.ui.sound.SoundManager;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ModuleListUI extends Screen {

    private ModuleManager moduleManager;
    private ModuleCategory category;
    private List<Module> modules;
    private Map<Module, Float> toggleStates;
    private int scrollOffset = 0;
    private int savedMouseX, savedMouseY;
    private int hoveredModule = -1;

    private int cardWidth, cardHeight = 65, cardSpacing = 8;

    // Settings panel state
    private int expandedModuleIndex = -1;
    private int settingsScrollOffset = 0;

    public ModuleListUI(ModuleCategory category) {
        super(Text.of(category.getName()));
        this.moduleManager = ModuleManager.getInstance();
        this.category = category;
        this.modules = moduleManager.getModulesByCategory(category);
        this.toggleStates = new HashMap<>();
        for (Module m : modules) {
            toggleStates.put(m, m.isEnabled() ? 1.0f : 0.0f);
        }
    }

    @Override
    protected void init() { super.init(); cardWidth = this.width - 60; }

    @Override
    public void render(net.minecraft.client.gui.DrawContext context, int mouseX, int mouseY, float delta) {
        savedMouseX = mouseX;
        savedMouseY = mouseY;
        VoidRender.updateAnimTime(delta * 0.05f);

        VoidRender.drawGradient(context, 0, 0, this.width, this.height, VoidRender.COLOR_PRIMARY, VoidRender.COLOR_BACKGROUND);
        int overlayAlpha = (int) (200 * VoidRender.getCurrent().backgroundOpacity);
        context.fill(0, 0, this.width, this.height, (overlayAlpha << 24));

        int centerX = this.width / 2;
        VoidRender.drawCenteredGlowText(context, category.getIcon() + " " + category.getName().toUpperCase(), centerX, 20, VoidRender.COLOR_ACCENT, VoidRender.glowPulse());

        int activeCount = (int) modules.stream().filter(Module::isEnabled).count();
        context.drawCenteredTextWithShadow(this.textRenderer, Text.of("\u00a77" + activeCount + "/" + modules.size() + " active"), centerX, 38, VoidRender.COLOR_TEXT);

        hoveredModule = -1;
        int y = 55 - scrollOffset;

        for (int i = 0; i < modules.size(); i++) {
            Module module = modules.get(i);
            int cardH = cardHeight;
            boolean expanded = (i == expandedModuleIndex && module.hasSettings());
            if (expanded) {
                int settingsCount = module.getSettings().size();
                cardH = cardHeight + 8 + settingsCount * 32 + 8; // extra height for settings
            }

            if (y + cardH < 45 || y > this.height - 50) {
                y += cardH + cardSpacing;
                continue;
            }

            boolean hover = mouseX >= 30 && mouseX <= 30 + cardWidth && mouseY >= y && mouseY <= y + cardHeight;
            if (hover) hoveredModule = i;

            float toggleProgress = toggleStates.getOrDefault(module, module.isEnabled() ? 1.0f : 0.0f);

            // Card background
            int bg = hover ? VoidRender.COLOR_HOVER : VoidRender.COLOR_SURFACE;
            int border = module.isEnabled() ? VoidRender.COLOR_ACCENT : VoidRender.COLOR_BORDER;
            if (expanded) {
                VoidRender.drawRoundedRect(context, 30, y, cardWidth, cardH, 8, bg);
                // Top border only
                ctx_fill(context, 30, y, 30 + cardWidth, y + 1, border);
            } else {
                VoidRender.drawRoundedRectWithBorder(context, 30, y, cardWidth, cardH, 8, bg, border);
            }
            if (module.isEnabled()) VoidRender.drawGlowBorder(context, 30, y, cardWidth, cardH, VoidRender.COLOR_ACCENT, 0.15f);            // Module info with dependency status icon
            String depIcon = "";
            if (module.hasDependencies()) {
                if (module.isEnabled()) depIcon = "\u00a7a\u2714 ";
                else if (module.wasAutoDisabledByDeps()) depIcon = "\u00a7c\u2718 ";
                else if (!module.areDependenciesMet()) depIcon = "\u00a7e\u26a0 ";
                else depIcon = "\u00a77\u25cb ";
            }
            context.drawTextWithShadow(this.textRenderer, Text.of(depIcon + "\u00a7f" + module.getName()), 45, y + 10, VoidRender.COLOR_TEXT);
            context.drawTextWithShadow(this.textRenderer, Text.of("\u00a77" + module.getDescription()), 45, y + 24, VoidRender.COLOR_TEXT_SECONDARY);
            
            String status = module.isPaused() ? "\u00a7e\u23f8 PAUSED" : module.isEnabled() ? "\u00a7a\u25b6 RUNNING" : "\u00a77\u25cb OFF";
            if (module.wasAutoDisabledByDeps()) status = "\u00a7c\u2718 DEPS";
            context.drawTextWithShadow(this.textRenderer, Text.of(status), 45, y + 38, VoidRender.COLOR_TEXT);
            
            // Show rich tooltip on hover
            if (hover && !expanded) {
                java.util.List<String> tooltip = new java.util.ArrayList<>();
                tooltip.add("\u00a7f\u00a7l" + module.getName());
                tooltip.add("\u00a77" + module.getDescription());
                if (module.hasSettings()) {
                    tooltip.add("\u00a75⚙ " + module.getSettings().size() + " settings (click gear to edit)");
                }
                if (module.hasDependencies()) {
                    if (!module.areDependenciesMet()) {
                        tooltip.add("\u00a7c⚠ " + module.getFailedDependencyDesc());
                    } else {
                        tooltip.add("\u00a7a✔ Dependencies met");
                    }
                }
                tooltip.add("\u00a77Status: " + (module.isEnabled() ? "\u00a7aENABLED" : "\u00a7cDISABLED"));
                VoidRender.drawTooltip(context, tooltip, mouseX + 10, mouseY - tooltip.size() * 12);
            }

            // Settings gear icon
            if (module.hasSettings()) {
                String gear = expanded ? "\u00a7c\u2699" : "\u00a77\u2699";
                context.drawTextWithShadow(this.textRenderer, Text.of(gear), 30 + cardWidth - 80, y + 12, VoidRender.COLOR_TEXT);
            }

            VoidRender.drawToggle(context, 30 + cardWidth - 55, y + (cardHeight - 20) / 2, module.isEnabled(), toggleProgress);

            // Render settings panel if expanded
            if (expanded) {
                renderSettingsPanel(context, module, 35, y + cardHeight + 4, cardWidth - 10);
            }

            y += cardH + cardSpacing;
        }

        // Bottom buttons
        int btnY = this.height - 40;
        renderBtn(context, 10, btnY, 60, "\u00a7c\u2190 Back");
        renderBtn(context, centerX - 50, btnY, 100, "\u00a7aStart All");
        renderBtn(context, centerX + 60, btnY, 100, "\u00a7cStop All");
    }

    private void renderSettingsPanel(net.minecraft.client.gui.DrawContext ctx, Module module, int x, int y, int w) {
        VoidRender.drawRoundedRectWithBorder(ctx, x, y, w, module.getSettings().size() * 32 + 8, 6,
            VoidRender.withAlpha(VoidRender.COLOR_BACKGROUND, 230), VoidRender.COLOR_ACCENT);

        ctx.drawTextWithShadow(this.textRenderer, Text.of("\u00a75\u00a7lSettings"), x + 8, y + 4, VoidRender.COLOR_ACCENT);

        int sy = y + 18;
        for (ModuleSetting setting : module.getSettings()) {
            // Label
            ctx.drawTextWithShadow(this.textRenderer, Text.of("\u00a7f" + setting.getLabel()), x + 8, sy + 2, VoidRender.COLOR_TEXT);

            int controlX = x + w - 120;
            int controlW = 110;

            switch (setting.getType()) {
                case TOGGLE -> {
                    VoidRender.drawToggle(ctx, controlX, sy, setting.getToggle(), setting.getToggle() ? 1.0f : 0.0f);
                    // Store hit area for click detection
                }
                case SLIDER -> {
                    float progress = (setting.getSlider() - setting.getSliderMin()) /
                        Math.max(0.001f, setting.getSliderMax() - setting.getSliderMin());
                    VoidRender.drawSlider(ctx, controlX, sy - 2, controlW, 20, progress,
                        VoidRender.COLOR_BORDER, VoidRender.COLOR_ACCENT);
                    // Value text
                    ctx.drawTextWithShadow(this.textRenderer, Text.of("\u00a7a" + setting.getDisplayValue()),
                        controlX + controlW + 4, sy + 2, VoidRender.COLOR_TEXT);
                }
                case NUMBER -> {
                    // [-] value [+]
                    VoidRender.drawRoundedRectWithBorder(ctx, controlX, sy, 26, 18, 4, VoidRender.COLOR_SURFACE, VoidRender.COLOR_BORDER);
                    ctx.drawCenteredTextWithShadow(this.textRenderer, Text.of("\u00a7c-"), controlX + 13, sy + 4, VoidRender.COLOR_TEXT);
                    ctx.drawCenteredTextWithShadow(this.textRenderer, Text.of("\u00a7a" + setting.getDisplayValue()),
                        controlX + 55, sy + 4, VoidRender.COLOR_TEXT);
                    VoidRender.drawRoundedRectWithBorder(ctx, controlX + controlW - 26, sy, 26, 18, 4, VoidRender.COLOR_SURFACE, VoidRender.COLOR_BORDER);
                    ctx.drawCenteredTextWithShadow(this.textRenderer, Text.of("\u00a7a+"), controlX + controlW - 13, sy + 4, VoidRender.COLOR_TEXT);
                }
                case DROPDOWN -> {
                    VoidRender.drawDropdown(ctx, controlX, sy, controlW, 18, setting.getDisplayValue(), false);
                }
            }

            // Tooltip on hover
            if (setting.getDescription() != null && !setting.getDescription().isEmpty()) {
                if (savedMouseX >= x && savedMouseX <= x + 150 && savedMouseY >= sy && savedMouseY <= sy + 16) {
                    VoidRender.drawTooltip(ctx, List.of(setting.getDescription()), savedMouseX + 10, savedMouseY - 15);
                }
            }

            sy += 32;
        }
    }

    private void ctx_fill(net.minecraft.client.gui.DrawContext ctx, int x1, int y1, int x2, int y2, int color) {
        ctx.fill(x1, y1, x2, y2, color);
    }

    private void renderBtn(net.minecraft.client.gui.DrawContext ctx, int x, int y, int w, String text) {
        boolean hover = savedMouseX >= x && savedMouseX <= x + w && savedMouseY >= y && savedMouseY <= y + 25;
        int bg = hover ? VoidRender.COLOR_HOVER : VoidRender.COLOR_SURFACE;
        VoidRender.drawRoundedRectWithBorder(ctx, x, y, w, 25, 6, bg, VoidRender.COLOR_BORDER);
        ctx.drawCenteredTextWithShadow(this.textRenderer, Text.of(text), x + w/2, y + 8, VoidRender.COLOR_TEXT);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int btnY = this.height - 40;
            int centerX = this.width / 2;

            // Back
            if (mouseX >= 10 && mouseX <= 70 && mouseY >= btnY && mouseY <= btnY + 25) {
                SoundManager.getInstance().playClick();
                close(); client.setScreen(new ModulesUI()); return true;
            }
            // Start All
            if (mouseX >= centerX - 50 && mouseX <= centerX + 50 && mouseY >= btnY && mouseY <= btnY + 25) {
                SoundManager.getInstance().playClick();
                for (Module m : modules) { if (!m.isEnabled()) m.enable(); }
                return true;
            }
            // Stop All
            if (mouseX >= centerX + 60 && mouseX <= centerX + 160 && mouseY >= btnY && mouseY <= btnY + 25) {
                SoundManager.getInstance().playClick();
                for (Module m : modules) { if (m.isEnabled()) m.disable(); }
                return true;
            }

            // Settings panel clicks
            if (expandedModuleIndex >= 0 && expandedModuleIndex < modules.size()) {
                Module expandedModule = modules.get(expandedModuleIndex);
                if (expandedModule.hasSettings()) {
                    if (handleSettingsClick(expandedModule, mouseX, mouseY)) {
                        return true;
                    }
                }
            }

            // Module cards - click on gear icon to expand, click on toggle to toggle
            if (hoveredModule >= 0 && hoveredModule < modules.size()) {
                Module module = modules.get(hoveredModule);

                // Check if clicked on gear icon area (right side, top)
                if (module.hasSettings() && mouseX >= 30 + cardWidth - 90 && mouseX <= 30 + cardWidth - 70
                    && mouseY >= 55 - scrollOffset + hoveredModule * (cardHeight + cardSpacing) + 8
                    && mouseY <= 55 - scrollOffset + hoveredModule * (cardHeight + cardSpacing) + 24) {
                    SoundManager.getInstance().playClick();
                    expandedModuleIndex = (expandedModuleIndex == hoveredModule) ? -1 : hoveredModule;
                    settingsScrollOffset = 0;
                    return true;
                }

                // Click on toggle area
                int toggleX = 30 + cardWidth - 55;
                int cardY = 55 - scrollOffset + hoveredModule * (cardHeight + cardSpacing);
                if (mouseX >= toggleX && mouseX <= toggleX + 40 && mouseY >= cardY && mouseY <= cardY + cardHeight) {
                    SoundManager.getInstance().playClick();
                    module.toggle();
                    toggleStates.put(module, module.isEnabled() ? 1.0f : 0.0f);
                    if (module.isEnabled()) SoundManager.getInstance().playToggleOn();
                    else SoundManager.getInstance().playToggleOff();
                    return true;
                }

                // Click elsewhere on card = toggle too
                SoundManager.getInstance().playClick();
                module.toggle();
                toggleStates.put(module, module.isEnabled() ? 1.0f : 0.0f);
                if (module.isEnabled()) SoundManager.getInstance().playToggleOn();
                else SoundManager.getInstance().playToggleOff();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private boolean handleSettingsClick(Module module, double mouseX, double mouseY) {
        // Calculate the settings panel position for expandedModuleIndex
        int y = 55 - scrollOffset;
        for (int i = 0; i < expandedModuleIndex; i++) {
            Module m = modules.get(i);
            int ch = cardHeight;
            if (i == expandedModuleIndex && m.hasSettings()) {
                ch = cardHeight + 8 + m.getSettings().size() * 32 + 8;
            }
            y += ch + cardSpacing;
        }

        int panelY = y + cardHeight + 4;
        int panelX = 35;
        int panelW = cardWidth - 10;
        int sy = panelY + 18;

        for (ModuleSetting setting : module.getSettings()) {
            int controlX = panelX + panelW - 120;
            int controlW = 110;

            switch (setting.getType()) {
                case TOGGLE -> {
                    if (mouseX >= controlX && mouseX <= controlX + 40 && mouseY >= sy && mouseY <= sy + 20) {
                        SoundManager.getInstance().playToggle();
                        setting.increment();
                        VoidConfig.getInstance().onModuleSettingChanged(module);
                        return true;
                    }
                }
                case SLIDER -> {
                    if (mouseX >= controlX && mouseX <= controlX + controlW && mouseY >= sy - 2 && mouseY <= sy + 18) {
                        float ratio = (float) Math.max(0, Math.min(1,
                            (mouseX - controlX) / controlW));
                        float newValue = setting.getSliderMin() + ratio * (setting.getSliderMax() - setting.getSliderMin());
                        // Snap to step
                        float step = setting.getSliderStep();
                        newValue = Math.round(newValue / step) * step;
                        setting.setSlider(newValue);
                        VoidConfig.getInstance().onModuleSettingChanged(module);
                        SoundManager.getInstance().playClick();
                        return true;
                    }
                }
                case NUMBER -> {
                    // [-] button
                    if (mouseX >= controlX && mouseX <= controlX + 26 && mouseY >= sy && mouseY <= sy + 18) {
                        SoundManager.getInstance().playClick();
                        setting.decrement();
                        VoidConfig.getInstance().onModuleSettingChanged(module);
                        return true;
                    }
                    // [+] button
                    if (mouseX >= controlX + controlW - 26 && mouseX <= controlX + controlW && mouseY >= sy && mouseY <= sy + 18) {
                        SoundManager.getInstance().playClick();
                        setting.increment();
                        VoidConfig.getInstance().onModuleSettingChanged(module);
                        return true;
                    }
                }
                case DROPDOWN -> {
                    if (mouseX >= controlX && mouseX <= controlX + controlW && mouseY >= sy && mouseY <= sy + 18) {
                        SoundManager.getInstance().playClick();
                        setting.increment();
                        VoidConfig.getInstance().onModuleSettingChanged(module);
                        return true;
                    }
                }
            }

            sy += 32;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        scrollOffset -= (int) (verticalAmount * 20);
        scrollOffset = Math.max(0, scrollOffset);

        // Calculate total content height including expanded settings
        int totalHeight = 0;
        for (int i = 0; i < modules.size(); i++) {
            int ch = cardHeight;
            if (i == expandedModuleIndex && modules.get(i).hasSettings()) {
                ch = cardHeight + 8 + modules.get(i).getSettings().size() * 32 + 8;
            }
            totalHeight += ch + cardSpacing;
        }

        int maxScroll = Math.max(0, totalHeight - (this.height - 100));
        scrollOffset = Math.min(scrollOffset, maxScroll);
        return true;
    }

    @Override
    public boolean shouldPause() { return false; }
}
