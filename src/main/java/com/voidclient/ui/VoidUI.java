package com.voidclient.ui;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleManager;
import com.voidclient.safety.SafetySystem;
import com.voidclient.ui.render.VoidRender;
import com.voidclient.ui.render.Animation;
import com.voidclient.ui.sound.SoundManager;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

public class VoidUI extends Screen {
    
    private ModuleManager moduleManager;
    private SafetySystem safetySystem;
    
    private Animation fadeIn;
    private Animation titleGlow;
    
    private List<Particle> particles;
    private float particleTimer = 0;
    
    // Button layout
    private int buttonWidth = 120;
    private int buttonHeight = 50;
    private int buttonSpacing = 15;
    private int buttonsStartX;
    private int buttonsStartY = 110;
    
    public VoidUI() {
        super(Text.of("Void Client"));
        moduleManager = ModuleManager.getInstance();
        safetySystem = VoidClientMod.getInstance().getSafetySystem();
        particles = new ArrayList<>();
    }
    
    @Override
    protected void init() {
        super.init();
        fadeIn = Animation.fadeIn(15);
        titleGlow = new Animation(0.3f, 0.8f, 30, Animation.EasingType.EASE_IN_OUT);
        particles.clear();
        for (int i = 0; i < 30; i++) {
            particles.add(new Particle(
                (float) (Math.random() * this.width),
                (float) (Math.random() * this.height),
                (float) (Math.random() * 0.5f + 0.2f),
                (float) (Math.random() * 0.3f + 0.1f)
            ));
        }
        buttonsStartX = this.width / 2 - (buttonWidth * 3 + buttonSpacing * 2) / 2;
    }
    
    @Override
    public void tick() {
        super.tick();
        if (fadeIn != null && !fadeIn.isComplete()) fadeIn.tick();
        if (titleGlow != null) {
            titleGlow.tick();
            if (titleGlow.isComplete()) titleGlow.reset();
        }
        particleTimer += 0.02f;
        for (Particle p : particles) p.update();
    }
    
    @Override
    public void render(net.minecraft.client.gui.DrawContext context, int mouseX, int mouseY, float delta) {
        VoidRender.updateAnimTime(delta * 0.05f);
        
        VoidRender.drawGradient(context, 0, 0, this.width, this.height, VoidRender.COLOR_PRIMARY, VoidRender.COLOR_BACKGROUND);
        for (Particle p : particles) p.render(context);
        
        int overlayAlpha = (int) (200 * VoidRender.getCurrent().backgroundOpacity);
        context.fill(0, 0, this.width, this.height, (overlayAlpha << 24));
        
        int centerX = this.width / 2;
        float glow = titleGlow != null ? titleGlow.getValue() : 0.5f;
        
        VoidRender.drawCenteredGlowText(context, "VOID", centerX, 30, VoidRender.COLOR_ACCENT, glow);
        VoidRender.drawCenteredGlowText(context, "CLIENT", centerX, 50, VoidRender.COLOR_ACCENT2, glow * 0.7f);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.of("§7v1.0.0"), centerX, 70, 0xFFFFFF);
        
        int lineWidth = 200;
        VoidRender.drawGradient(context, centerX - lineWidth/2, 82, lineWidth, 2, VoidRender.COLOR_ACCENT, VoidRender.COLOR_ACCENT2);
        
        renderStatusBar(context, centerX);
        
        int y1 = buttonsStartY;
        int y2 = y1 + buttonHeight + buttonSpacing;
        
        // Row 1
        boolean h0 = isHover(mouseX, mouseY, buttonsStartX, y1);
        boolean h1 = isHover(mouseX, mouseY, buttonsStartX + buttonWidth + buttonSpacing, y1);
        boolean h2 = isHover(mouseX, mouseY, buttonsStartX + (buttonWidth + buttonSpacing) * 2, y1);
        
        // Row 2
        boolean h3 = isHover(mouseX, mouseY, buttonsStartX, y2);
        boolean h4 = isHover(mouseX, mouseY, buttonsStartX + buttonWidth + buttonSpacing, y2);
        boolean h5 = isHover(mouseX, mouseY, buttonsStartX + (buttonWidth + buttonSpacing) * 2, y2);
        
        renderMenuButton(context, buttonsStartX, y1, buttonWidth, buttonHeight, "⚡", "MODULES", getActiveCount() + " active", h0);
        renderMenuButton(context, buttonsStartX + buttonWidth + buttonSpacing, y1, buttonWidth, buttonHeight, "🏗️", "BUILD", "Wand", h1);
        renderMenuButton(context, buttonsStartX + (buttonWidth + buttonSpacing) * 2, y1, buttonWidth, buttonHeight, "📁", "PRESETS", "Saved", h2);
        renderMenuButton(context, buttonsStartX, y2, buttonWidth, buttonHeight, "📊", "STATUS", getStatusText(), h3);
        renderMenuButton(context, buttonsStartX + buttonWidth + buttonSpacing, y2, buttonWidth, buttonHeight, "⚙️", "SETTINGS", "Configure", h4);
        renderMenuButton(context, buttonsStartX + (buttonWidth + buttonSpacing) * 2, y2, buttonWidth, buttonHeight, "❓", "HELP", "Info", h5);
        
        // Quick Presets row
        int y3 = y2 + buttonHeight + buttonSpacing + 10;
        int presetBtnWidth = 85;
        int presetSpacing = 10;
        int totalPresetWidth = 4 * presetBtnWidth + 3 * presetSpacing;
        int presetStartX = centerX - totalPresetWidth / 2;
        
        context.drawCenteredTextWithShadow(this.textRenderer, Text.of("§5§lQuick Presets"), centerX, y3 - 2, VoidRender.COLOR_ACCENT);
        y3 += 14;
        
        boolean hp0 = isHover(mouseX, mouseY, presetStartX, y3, presetBtnWidth, 30);
        boolean hp1 = isHover(mouseX, mouseY, presetStartX + presetBtnWidth + presetSpacing, y3, presetBtnWidth, 30);
        boolean hp2 = isHover(mouseX, mouseY, presetStartX + 2*(presetBtnWidth + presetSpacing), y3, presetBtnWidth, 30);
        boolean hp3 = isHover(mouseX, mouseY, presetStartX + 3*(presetBtnWidth + presetSpacing), y3, presetBtnWidth, 30);
        
        renderPresetButton(context, presetStartX, y3, presetBtnWidth, 30, "⚔ PvP", hp0);
        renderPresetButton(context, presetStartX + presetBtnWidth + presetSpacing, y3, presetBtnWidth, 30, "⛏ Mining", hp1);
        renderPresetButton(context, presetStartX + 2*(presetBtnWidth + presetSpacing), y3, presetBtnWidth, 30, "🌾 Farm AFK", hp2);
        renderPresetButton(context, presetStartX + 3*(presetBtnWidth + presetSpacing), y3, presetBtnWidth, 30, "⏹ Stop All", hp3);
        
        context.drawCenteredTextWithShadow(this.textRenderer, Text.of("§7Press §fV§7 to open • §fK§7 for emergency stop"), centerX, this.height - 20, 0xFFFFFF);
    }
    
    private void renderPresetButton(net.minecraft.client.gui.DrawContext context, int x, int y, int w, int h, String text, boolean hover) {
        int bg = hover ? VoidRender.COLOR_HOVER : VoidRender.COLOR_SURFACE;
        int border = hover ? VoidRender.COLOR_ACCENT : VoidRender.COLOR_BORDER;
        VoidRender.drawRoundedRectWithBorder(context, x, y, w, h, 6, bg, border);
        if (hover) VoidRender.drawGlowBorder(context, x, y, w, h, VoidRender.COLOR_ACCENT, 0.2f);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.of(text), x + w/2, y + 10, VoidRender.COLOR_TEXT);
    }
    
    private boolean isHover(int mouseX, int mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
    }
    
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);
        
        int y1 = buttonsStartY;
        int y2 = y1 + buttonHeight + buttonSpacing;
        
        // Modules
        if (isHover((int) mouseX, (int) mouseY, buttonsStartX, y1)) {
            SoundManager.getInstance().playClick();
            close();
            client.setScreen(new ModulesUI());
            return true;
        }
        // Build
        if (isHover((int) mouseX, (int) mouseY, buttonsStartX + buttonWidth + buttonSpacing, y1)) {
            SoundManager.getInstance().playClick();
            close();
            client.setScreen(new BuildUI());
            return true;
        }
        // Presets
        if (isHover((int) mouseX, (int) mouseY, buttonsStartX + (buttonWidth + buttonSpacing) * 2, y1)) {
            SoundManager.getInstance().playClick();
            close();
            client.setScreen(new PresetsUI());
            return true;
        }
        // Status
        if (isHover((int) mouseX, (int) mouseY, buttonsStartX, y2)) {
            SoundManager.getInstance().playClick();
            close();
            client.setScreen(new StatusUI());
            return true;
        }
        // Settings
        if (isHover((int) mouseX, (int) mouseY, buttonsStartX + buttonWidth + buttonSpacing, y2)) {
            SoundManager.getInstance().playClick();
            close();
            client.setScreen(new SettingsUI());
            return true;
        }
        // Help
        if (isHover((int) mouseX, (int) mouseY, buttonsStartX + (buttonWidth + buttonSpacing) * 2, y2)) {
            SoundManager.getInstance().playClick();
            close();
            client.setScreen(new HelpUI());
            return true;
        }
        
        // Quick Presets
        int y3 = y2 + buttonHeight + buttonSpacing + 10 + 14;
        int presetBtnWidth = 85;
        int presetSpacing = 10;
        int totalPresetWidth = 4 * presetBtnWidth + 3 * presetSpacing;
        int presetStartX = this.width / 2 - totalPresetWidth / 2;
        
        if (isHover((int) mouseX, (int) mouseY, presetStartX, y3, presetBtnWidth, 30)) {
            SoundManager.getInstance().playClick();
            activatePreset("pvp");
            return true;
        }
        if (isHover((int) mouseX, (int) mouseY, presetStartX + presetBtnWidth + presetSpacing, y3, presetBtnWidth, 30)) {
            SoundManager.getInstance().playClick();
            activatePreset("mining");
            return true;
        }
        if (isHover((int) mouseX, (int) mouseY, presetStartX + 2*(presetBtnWidth + presetSpacing), y3, presetBtnWidth, 30)) {
            SoundManager.getInstance().playClick();
            activatePreset("farm");
            return true;
        }
        if (isHover((int) mouseX, (int) mouseY, presetStartX + 3*(presetBtnWidth + presetSpacing), y3, presetBtnWidth, 30)) {
            SoundManager.getInstance().playClick();
            activatePreset("stop");
            return true;
        }
        
        return super.mouseClicked(mouseX, mouseY, button);
    }
    
    private void activatePreset(String preset) {
        moduleManager.stopAll();
        String activated = "";
        for (Module m : moduleManager.getModules()) {
            String name = m.getName().toLowerCase();
            boolean match = switch (preset) {
                case "pvp" -> name.contains("shield") || name.contains("totem") || name.contains("gapple") || name.contains("armor");
                case "mining" -> name.contains("strip") || name.contains("branch") || name.contains("eat");
                case "farm" -> name.contains("crop") || name.contains("tree") || name.contains("animal") || name.contains("sugar") || name.contains("monitor");
                default -> false;
            };
            if (match) {
                m.enable();
                if (!activated.isEmpty()) activated += ", ";
                activated += m.getName();
            }
        }
        if (preset.equals("stop")) {
            com.voidclient.notification.NotificationManager.getInstance().info("All modules stopped");
        } else {
            com.voidclient.notification.NotificationManager.getInstance().success("Preset: " + activated);
        }
    }
    
    private boolean isHover(int mouseX, int mouseY, int x, int y) {
        return mouseX >= x && mouseX <= x + buttonWidth && mouseY >= y && mouseY <= y + buttonHeight;
    }
    
    private void renderStatusBar(net.minecraft.client.gui.DrawContext context, int centerX) {
        int barY = 90;
        int barWidth = 300;
        int barHeight = 16;
        int barX = centerX - barWidth / 2;
        
        VoidRender.drawRoundedRectWithBorder(context, barX, barY, barWidth, barHeight, 8, VoidRender.COLOR_SURFACE, VoidRender.COLOR_BORDER);
        
        SafetySystem.HazardLevel hazard = safetySystem.getCurrentHazardLevel();
        String safetyIcon;
        int safetyColor;
        switch (hazard) {
            case CRITICAL -> { safetyIcon = "⚠ CRITICAL"; safetyColor = VoidRender.COLOR_ERROR; }
            case HIGH -> { safetyIcon = "⚠ HIGH"; safetyColor = VoidRender.COLOR_WARNING; }
            case MEDIUM -> { safetyIcon = "⚠ MEDIUM"; safetyColor = 0xFFFFAA00; }
            default -> { safetyIcon = "✓ SAFE"; safetyColor = VoidRender.COLOR_SUCCESS; }
        }
        context.drawTextWithShadow(this.textRenderer, Text.of(safetyIcon), barX + 8, barY + 4, safetyColor);
        context.drawTextWithShadow(this.textRenderer, Text.of("Active: " + getActiveCount()), barX + 80, barY + 4, VoidRender.COLOR_TEXT);
        
        long uptime = VoidClientMod.getInstance().getUptime();
        long hours = uptime / 3600000;
        long minutes = (uptime % 3600000) / 60000;
        context.drawTextWithShadow(this.textRenderer, Text.of("§7" + String.format("%dh %dm", hours, minutes)), barX + barWidth - 60, barY + 4, VoidRender.COLOR_TEXT_SECONDARY);
    }
    
    private void renderMenuButton(net.minecraft.client.gui.DrawContext context, int x, int y, int w, int h, String icon, String title, String subtitle, boolean hover) {
        int bgColor = hover ? VoidRender.COLOR_HOVER : VoidRender.COLOR_SURFACE;
        int borderColor = hover ? VoidRender.COLOR_ACCENT : VoidRender.COLOR_BORDER;
        VoidRender.drawRoundedRectWithBorder(context, x, y, w, h, 8, bgColor, borderColor);
        if (hover) VoidRender.drawGlowBorder(context, x, y, w, h, VoidRender.COLOR_ACCENT, 0.3f);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.of(icon), x + w/2, y + 8, VoidRender.COLOR_TEXT);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.of(title), x + w/2, y + 22, VoidRender.COLOR_TEXT);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.of("§7" + subtitle), x + w/2, y + 34, VoidRender.COLOR_TEXT_SECONDARY);
    }
    
    private int getActiveCount() { return (int) moduleManager.getModules().stream().filter(Module::isEnabled).count(); }
    private String getStatusText() { int a = getActiveCount(); return a > 0 ? a + " running" : "Idle"; }
    
    private class Particle {
        float x, y, size, speed, alpha, vx, vy;
        Particle(float x, float y, float size, float speed) {
            this.x = x; this.y = y; this.size = size; this.speed = speed;
            this.alpha = (float) (Math.random() * 0.3 + 0.1);
            this.vx = (float) (Math.random() * 0.2 - 0.1);
            this.vy = (float) (Math.random() * -0.3 - 0.1);
        }
        void update() {
            x += vx; y += vy;
            if (y < -10) y = height + 10;
            if (x < -10) x = width + 10;
            if (x > width + 10) x = -10;
            alpha = (float) (Math.sin(particleTimer * speed * 10) * 0.1 + 0.2);
        }
        void render(net.minecraft.client.gui.DrawContext context) {
            int color = VoidRender.withAlpha(VoidRender.COLOR_ACCENT, alpha);
            int s = (int) (size * 4);
            context.fill((int) x, (int) y, (int) x + s, (int) y + s, color);
        }
    }
    
    @Override
    public boolean shouldPause() { return false; }
}
