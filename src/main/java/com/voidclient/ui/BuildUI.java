package com.voidclient.ui;

import com.voidclient.build.WandSelection;
import com.voidclient.ui.render.VoidRender;
import com.voidclient.ui.sound.SoundManager;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

public class BuildUI extends Screen {
    
    private WandSelection selection;
    private int savedMouseX, savedMouseY;
    
    public BuildUI() {
        super(Text.of("Build"));
        selection = WandSelection.getInstance();
    }
    
    @Override
    protected void init() { super.init(); }
    
    @Override
    public void render(net.minecraft.client.gui.DrawContext context, int mouseX, int mouseY, float delta) {
        savedMouseX = mouseX;
        savedMouseY = mouseY;
        VoidRender.updateAnimTime(delta * 0.05f);
        
        VoidRender.drawGradient(context, 0, 0, this.width, this.height, VoidRender.COLOR_PRIMARY, VoidRender.COLOR_BACKGROUND);
        int overlayAlpha = (int) (200 * VoidRender.getCurrent().backgroundOpacity);
        context.fill(0, 0, this.width, this.height, (overlayAlpha << 24));
        int centerX = this.width / 2;
        
        VoidRender.drawCenteredGlowText(context, "BUILD SYSTEM", centerX, 20, VoidRender.COLOR_ACCENT, VoidRender.glowPulse());
        context.drawCenteredTextWithShadow(this.textRenderer, Text.of("§7Use wand to select area, then build"), centerX, 38, VoidRender.COLOR_TEXT_SECONDARY);
        
        int panelWidth = 350;
        int panelX = centerX - panelWidth / 2;
        VoidRender.drawRoundedRectWithBorder(context, panelX, 55, panelWidth, 100, 8, VoidRender.COLOR_SURFACE, VoidRender.COLOR_BORDER);
        context.drawTextWithShadow(this.textRenderer, Text.of("§l§5Selection Info"), panelX + 15, 65, VoidRender.COLOR_TEXT);
        
        if (selection.hasSelection()) {
            context.drawTextWithShadow(this.textRenderer, Text.of("§7Pos 1: §f" + fmt(selection.getPosition1())), panelX + 15, 85, VoidRender.COLOR_TEXT);
            context.drawTextWithShadow(this.textRenderer, Text.of("§7Pos 2: §f" + fmt(selection.getPosition2())), panelX + 15, 100, VoidRender.COLOR_TEXT);
            context.drawTextWithShadow(this.textRenderer, Text.of("§7Size: §f" + selection.getWidthX() + "x" + selection.getHeight() + "x" + selection.getWidthZ()), panelX + 15, 115, VoidRender.COLOR_TEXT);
        } else {
            context.drawTextWithShadow(this.textRenderer, Text.of("§7No selection - use wand"), panelX + 15, 90, VoidRender.COLOR_TEXT_SECONDARY);
        }
        
        String[] builds = {"🧱 Wall", "🏠 House", "🏰 Castle", "🗼 Tower", "🌉 Bridge", "🛤️ Road"};
        int bw = 100, bh = 40, bs = 10;
        int bsx = centerX - (3 * bw + 2 * bs) / 2;
        for (int i = 0; i < builds.length; i++) {
            int col = i % 3, row = i / 3;
            int bx = bsx + col * (bw + bs), by = 170 + row * (bh + bs);
            boolean h = mouseX >= bx && mouseX <= bx + bw && mouseY >= by && mouseY <= by + bh;
            VoidRender.drawRoundedRectWithBorder(context, bx, by, bw, bh, 6, h ? VoidRender.COLOR_HOVER : VoidRender.COLOR_SURFACE, VoidRender.COLOR_BORDER);
            if (h) VoidRender.drawGlowBorder(context, bx, by, bw, bh, VoidRender.COLOR_ACCENT, 0.2f);
            context.drawCenteredTextWithShadow(this.textRenderer, Text.of(builds[i]), bx + bw/2, by + 14, VoidRender.COLOR_TEXT);
        }
        
        int wandY = 170 + 2 * (bh + bs) + 20;
        boolean wh = mouseX >= centerX - 100 && mouseX <= centerX + 100 && mouseY >= wandY && mouseY <= wandY + 30;
        VoidRender.drawRoundedRectWithBorder(context, centerX - 100, wandY, 200, 30, 8, wh ? VoidRender.COLOR_HOVER : VoidRender.COLOR_SURFACE, VoidRender.COLOR_ACCENT);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.of("🪄 Get Wand"), centerX, wandY + 9, VoidRender.COLOR_TEXT);
        
        renderBackButton(context);
    }
    
    private String fmt(net.minecraft.util.math.BlockPos pos) {
        return pos == null ? "None" : pos.getX() + ", " + pos.getY() + ", " + pos.getZ();
    }
    
    private void renderBackButton(net.minecraft.client.gui.DrawContext context) {
        int x = 10, y = this.height - 40;
        boolean h = savedMouseX >= x && savedMouseX <= x + 60 && savedMouseY >= y && savedMouseY <= y + 25;
        VoidRender.drawRoundedRectWithBorder(context, x, y, 60, 25, 6, h ? VoidRender.COLOR_HOVER : VoidRender.COLOR_SURFACE, VoidRender.COLOR_BORDER);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.of("§c← Back"), x + 30, y + 8, VoidRender.COLOR_TEXT);
    }
    
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && mouseX >= 10 && mouseX <= 70 && mouseY >= this.height - 40 && mouseY <= this.height - 15) {
            SoundManager.getInstance().playClick();
            close();
            client.setScreen(new VoidUI());
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
    
    @Override
    public boolean shouldPause() { return false; }
}
