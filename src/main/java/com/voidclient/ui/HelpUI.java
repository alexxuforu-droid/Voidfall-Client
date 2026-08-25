package com.voidclient.ui;

import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleManager;
import com.voidclient.ui.render.VoidRender;
import com.voidclient.ui.sound.SoundManager;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

public class HelpUI extends VoidScreen {
    
    private int savedMouseX, savedMouseY;
    private int scrollOffset = 0;
    private int selectedTab = 0; // 0 = Keys, 1 = Modules, 2 = Tips
    
    public HelpUI() { super(Text.of("Help")); }
    
    @Override
    protected void init() { super.init(); }
    
        protected void renderContent(net.minecraft.client.gui.DrawContext context, int mouseX, int mouseY, float delta) {
        savedMouseX = mouseX;
        savedMouseY = mouseY;
        VoidRender.updateAnimTime(delta * 0.05f);
        
        VoidRender.drawGradient(context, 0, 0, this.width, this.height, VoidRender.COLOR_PRIMARY, VoidRender.COLOR_BACKGROUND);
        int overlayAlpha = (int) (200 * VoidRender.getCurrent().backgroundOpacity);
        context.fill(0, 0, this.width, this.height, (overlayAlpha << 24));
        int centerX = this.width / 2;
        
        VoidRender.drawCenteredGlowText(context, "HELP & INFO", centerX, 15, VoidRender.COLOR_ACCENT, VoidRender.glowPulse());
        
        // Tab bar
        String[] tabs = {"Controls", "Modules", "Tips"};
        int tabWidth = 90;
        int tabSpacing = 5;
        int tabsTotal = tabs.length * tabWidth + (tabs.length - 1) * tabSpacing;
        int tabsX = centerX - tabsTotal / 2;
        
        for (int i = 0; i < tabs.length; i++) {
            int tx = tabsX + i * (tabWidth + tabSpacing);
            boolean selected = i == selectedTab;
            boolean hover = mouseX >= tx && mouseX <= tx + tabWidth && mouseY >= 42 && mouseY <= 64;
            int bg = selected ? VoidRender.COLOR_ACCENT : (hover ? VoidRender.COLOR_HOVER : VoidRender.COLOR_SURFACE);
            int tc = selected ? VoidRender.COLOR_BACKGROUND : VoidRender.COLOR_TEXT;
            VoidRender.drawRoundedRect(context, tx, 42, tabWidth, 22, 6, bg);
            context.drawCenteredTextWithShadow(this.textRenderer, Text.of(tabs[i]), tx + tabWidth / 2, 49, tc);
        }
        
        // Content panel
        int pw = Math.min(500, this.width - 40);
        int px = centerX - pw / 2;
        int py = 72;
        int panelH = this.height - 115;
        VoidRender.drawRoundedRectWithBorder(context, px, py, pw, panelH, 8, VoidRender.COLOR_SURFACE, VoidRender.COLOR_BORDER);
        
        int y = py + 12 - scrollOffset;
        int cx = px + 16;
        int textWidth = pw - 32;
        
        switch (selectedTab) {
            case 0 -> renderControlsTab(context, cx, y, textWidth);
            case 1 -> renderModulesTab(context, cx, y, textWidth);
            case 2 -> renderTipsTab(context, cx, y, textWidth);
        }
        
        renderBackButton(context);
    }
    
    private void renderControlsTab(net.minecraft.client.gui.DrawContext c, int cx, int y, int w) {
        drawSectionHeader(c, cx, y, "⌨ KEYBINDS"); y += 22;
        drawKB(c, cx, y, "ESC", "Voidfall Client button"); y += 18;
        drawKB(c, cx, y, "J", "Quick start/stop first module"); y += 18;
        drawKB(c, cx, y, "K", "Emergency stop ALL modules"); y += 18;
        drawKB(c, cx, y, "P", "Pause/resume all modules"); y += 18;
        drawKB(c, cx, y, "H", "Toggle in-game HUD"); y += 26;
        
        drawSectionHeader(c, cx, y, "COMMANDS"); y += 22;
        drawCmd(c, cx, y, "/voidfall", "Open Void UI"); y += 16;
        drawCmd(c, cx, y, "/voidfall start <module>", "Start a specific module"); y += 16;
        drawCmd(c, cx, y, "/voidfall stop", "Stop all modules"); y += 16;
        drawCmd(c, cx, y, "/voidfall wand", "Get the selection wand"); y += 16;
        drawCmd(c, cx, y, "/voidfall list", "List all available modules"); y += 26;
        
        drawSectionHeader(c, cx, y, "MOUSE CONTROLS"); y += 22;
        drawTip(c, cx, y, "Left Click", "Toggle module ON/OFF"); y += 16;
        drawTip(c, cx, y, "Gear Icon", "Open module settings"); y += 16;
        drawTip(c, cx, y, "Scroll", "Scroll through module list"); y += 16;
        drawTip(c, cx, y, "Right Click", "Back in most menus"); y += 20;
    }
    
    private void renderModulesTab(net.minecraft.client.gui.DrawContext c, int cx, int y, int w) {
        drawSectionHeader(c, cx, y, "COMBAT MODULES"); y += 20;
        drawModuleInfo(c, cx, y, "Mob Grinder", "Kill mobs automatically. Use Stationary mode for mob farms"); y += 16;
        drawModuleInfo(c, cx, y, "Spawner Farm", "Find and camp mob spawners. Stationary mode = stay in place"); y += 16;
        drawModuleInfo(c, cx, y, "Blaze Farm", "Farm blazes in Nether. Needs sword + Nether dimension"); y += 16;
        drawModuleInfo(c, cx, y, "Enderman Farm", "Farm endermen in The End. Needs sword + End dimension"); y += 20;
        
        drawSectionHeader(c, cx, y, "MINING MODULES"); y += 20;
        drawModuleInfo(c, cx, y, "Strip Mining", "Auto mine 2x1 tunnels. Stationary = mine blocks in front"); y += 16;
        drawModuleInfo(c, cx, y, "Branch Mining", "Main corridor + branches every N blocks"); y += 16;
        drawModuleInfo(c, cx, y, "Quarry", "Mine entire wand selection area layer by layer"); y += 20;
        
        drawSectionHeader(c, cx, y, "FARMING MODULES"); y += 20;
        drawModuleInfo(c, cx, y, "Crop Farm", "Harvest and replant wheat, carrots, potatoes, etc."); y += 16;
        drawModuleInfo(c, cx, y, "Tree Farm", "Chop trees and replant saplings"); y += 16;
        drawModuleInfo(c, cx, y, "Animal Farm", "Breed and harvest animals automatically"); y += 20;
        
        drawSectionHeader(c, cx, y, "TRAVEL MODULES"); y += 20;
        drawModuleInfo(c, cx, y, "Boat Fly", "Fly while riding a boat! Space=up, Shift=down"); y += 16;
        drawModuleInfo(c, cx, y, "Elytra", "Auto-deploy elytra and glide to destinations"); y += 16;
        drawModuleInfo(c, cx, y, "Auto Bridge", "Place blocks under you while walking. Safe mode = auto-shift"); y += 20;
        
        drawSectionHeader(c, cx, y, "SAFETY MODULES"); y += 20;
        drawModuleInfo(c, cx, y, "Auto Totem", "Swap totem to offhand when low health"); y += 16;
        drawModuleInfo(c, cx, y, "Auto Gapple", "Eat golden apples when health is critical"); y += 16;
        drawModuleInfo(c, cx, y, "Safe Spot", "Run to safety when health is critical"); y += 16;
    }
    
    private void renderTipsTab(net.minecraft.client.gui.DrawContext c, int cx, int y, int w) {
        drawSectionHeader(c, cx, y, "TIPS & TRICKS"); y += 22;
        
        drawTipBox(c, cx, y, w, "Mob Farm AFK", "Use Mob Grinder in Stationary mode + AutoTotem + AutoGapple for safe AFK farming"); y += 32;
        drawTipBox(c, cx, y, w, "Mining Setup", "Strip Mine + AutoEat + AutoTotem for safe mining. Set target Y to 12 for diamonds"); y += 32;
        drawTipBox(c, cx, y, w, "Building with AutoBridge", "Hold W and let AutoBridge place blocks under you. Use Safe mode to prevent falls"); y += 32;
        drawTipBox(c, cx, y, w, "Boat Fly Escape", "Place a boat, get in, enable Boat Fly. Use it to escape dangerous areas quickly"); y += 32;
        drawTipBox(c, cx, y, w, "Wand Selection", "Use /void wand to get the selection wand. Left click = pos1, Right click = pos2"); y += 32;
        drawTipBox(c, cx, y, w, "Module Presets", "Save your favorite module combos in Presets for quick switching"); y += 32;
        drawTipBox(c, cx, y, w, "Stationary Modes", "Most combat & mining modules have Stationary mode for AFK farms"); y += 32;
        drawTipBox(c, cx, y, w, "Dependencies", "Modules auto-disable when requirements aren't met (e.g., no sword for combat)") ; y += 32;
        drawTipBox(c, cx, y, w, "Emergency Stop", "Press K at any time to instantly stop everything"); y += 32;
        drawTipBox(c, cx, y, w, "Statistics", "Check Status screen to track your session progress"); y += 20;
        
        VoidRender.drawGradient(c, cx, y, w, 2, VoidRender.COLOR_ACCENT, VoidRender.COLOR_ACCENT2);
    }
    
    private void drawSectionHeader(net.minecraft.client.gui.DrawContext c, int x, int y, String text) {
        c.drawCenteredTextWithShadow(this.textRenderer, Text.of("§l§5" + text), x + 150, y, VoidRender.COLOR_ACCENT);
    }
    
    private void drawKB(net.minecraft.client.gui.DrawContext c, int x, int y, String key, String desc) {
        VoidRender.drawRoundedRectWithBorder(c, x, y, 32, 15, 4, VoidRender.COLOR_HOVER, VoidRender.COLOR_ACCENT);
        c.drawCenteredTextWithShadow(this.textRenderer, Text.of("§f" + key), x + 16, y + 4, VoidRender.COLOR_TEXT);
        c.drawTextWithShadow(this.textRenderer, Text.of("§7" + desc), x + 42, y + 4, VoidRender.COLOR_TEXT);
    }
    
    private void drawCmd(net.minecraft.client.gui.DrawContext c, int x, int y, String cmd, String desc) {
        c.drawTextWithShadow(this.textRenderer, Text.of("§b" + cmd), x, y, VoidRender.COLOR_ACCENT);
        c.drawTextWithShadow(this.textRenderer, Text.of("§7" + desc), x + 180, y, VoidRender.COLOR_TEXT);
    }
    
    private void drawTip(net.minecraft.client.gui.DrawContext c, int x, int y, String label, String desc) {
        c.drawTextWithShadow(this.textRenderer, Text.of("§f§l" + label), x, y, VoidRender.COLOR_TEXT);
        c.drawTextWithShadow(this.textRenderer, Text.of("§7" + desc), x + 120, y, VoidRender.COLOR_TEXT_SECONDARY);
    }
    
    private void drawModuleInfo(net.minecraft.client.gui.DrawContext c, int x, int y, String name, String desc) {
        c.drawTextWithShadow(this.textRenderer, Text.of("§a§l" + name), x, y, VoidRender.COLOR_SUCCESS);
        c.drawTextWithShadow(this.textRenderer, Text.of("§7" + desc), x + 130, y, VoidRender.COLOR_TEXT_SECONDARY);
    }
    
    private void drawTipBox(net.minecraft.client.gui.DrawContext c, int x, int y, int w, String title, String desc) {
        VoidRender.drawRoundedRectWithBorder(c, x, y, w, 28, 6, VoidRender.COLOR_HOVER, VoidRender.COLOR_BORDER);
        c.drawTextWithShadow(this.textRenderer, Text.of("§e§l" + title), x + 8, y + 4, VoidRender.COLOR_WARNING);
        c.drawTextWithShadow(this.textRenderer, Text.of("§7" + desc), x + 8, y + 16, VoidRender.COLOR_TEXT);
    }
    
    private void renderBackButton(net.minecraft.client.gui.DrawContext context) {
        int x = 10, y = this.height - 40;
        boolean h = savedMouseX >= x && savedMouseX <= x + 60 && savedMouseY >= y && savedMouseY <= y + 25;
        VoidRender.drawRoundedRectWithBorder(context, x, y, 60, 25, 6, h ? VoidRender.COLOR_HOVER : VoidRender.COLOR_SURFACE, VoidRender.COLOR_BORDER);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.of("§c← Back"), x + 30, y + 8, VoidRender.COLOR_TEXT);
    }
    
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            // Tab clicks
            int centerX = this.width / 2;
            String[] tabs = {"Controls", "Modules", "Tips"};
            int tabWidth = 90;
            int tabSpacing = 5;
            int tabsTotal = tabs.length * tabWidth + (tabs.length - 1) * tabSpacing;
            int tabsX = centerX - tabsTotal / 2;
            
            for (int i = 0; i < tabs.length; i++) {
                int tx = tabsX + i * (tabWidth + tabSpacing);
                if (mouseX >= tx && mouseX <= tx + tabWidth && mouseY >= 42 && mouseY <= 64) {
                    SoundManager.getInstance().playClick();
                    selectedTab = i;
                    scrollOffset = 0;
                    return true;
                }
            }
            
            // Back button
            if (mouseX >= 10 && mouseX <= 70 && mouseY >= this.height - 40 && mouseY <= this.height - 15) {
                SoundManager.getInstance().playClick();
                close();
                client.setScreen(new VoidUI());
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
    
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        scrollOffset -= (int) (verticalAmount * 20);
        scrollOffset = Math.max(0, scrollOffset);
        scrollOffset = Math.min(scrollOffset, 400);
        return true;
    }
    
    @Override
    public boolean shouldPause() { return false; }
}
