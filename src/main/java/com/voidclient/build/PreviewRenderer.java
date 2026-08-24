package com.voidclient.build;

import com.voidclient.ui.render.VoidRender;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

public class PreviewRenderer {
    
    private static boolean enabled = true;
    private static int previewColor = 0x00FF00;
    
    // Static render method called from mixin
    public static void render(DrawContext context) {
        if (!enabled) return;
        
        WandSelection selection = WandSelection.getInstance();
        if (!selection.hasSelection()) return;
        
        BlockPos min = selection.getMinCorner();
        BlockPos max = selection.getMaxCorner();
        if (min == null || max == null) return;
        
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.cameraEntity == null) return;
        
        // Draw selection info text on screen
        int screenWidth = client.getWindow().getScaledWidth();
        String info = selection.getSelectionInfo();
        
        VoidRender.drawRoundedRectWithBorder(context, screenWidth / 2 - 80, 5, 160, 20, 4,
            VoidRender.withAlpha(VoidRender.COLOR_SURFACE, 200), VoidRender.withAlpha(previewColor, 200));
        
        context.drawCenteredTextWithShadow(client.textRenderer, 
            net.minecraft.text.Text.of("§a" + info),
            screenWidth / 2, 10, 0xFFFFFF);
    }
    
    public static void setEnabled(boolean e) { enabled = e; }
    public static boolean isEnabled() { return enabled; }
    public static void setPreviewColor(int color) { previewColor = color; }
    public static int getPreviewColor() { return previewColor; }
}
