package com.voidclient.mixin;

import com.voidclient.build.PreviewRenderer;
import com.voidclient.build.WandSelection;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldRenderer.class)
public class WorldRendererMixin {

    @Inject(method = "render(Lnet/minecraft/client/render/RenderTickCounter;ZLnet/minecraft/client/render/Camera;Lnet/minecraft/client/render/GameRenderer;Lnet/minecraft/client/render/LightmapTextureManager;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V", at = @At("TAIL"))
    private void onRenderWorld(RenderTickCounter tickCounter, boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer, LightmapTextureManager lightmapTextureManager, Matrix4f positionMatrix, Matrix4f projectionMatrix, CallbackInfo ci) {
        if (!PreviewRenderer.isEnabled()) return;
        
        WandSelection selection = WandSelection.getInstance();
        if (!selection.hasSelection()) return;
        
        BlockPos min = selection.getMinCorner();
        BlockPos max = selection.getMaxCorner();
        if (min == null || max == null) return;

        // Draw ghost box for wand selection
        drawGhostBox(camera, min, max);
    }

    private void drawGhostBox(Camera camera, BlockPos min, BlockPos max) {
        double camX = camera.getPos().x;
        double camY = camera.getPos().y;
        double camZ = camera.getPos().z;

        double minX = Math.min(min.getX(), max.getX());
        double maxX = Math.max(min.getX(), max.getX()) + 1;
        double minY = Math.min(min.getY(), max.getY());
        double maxY = Math.max(min.getY(), max.getY()) + 1;
        double minZ = Math.min(min.getZ(), max.getZ());
        double maxZ = Math.max(min.getZ(), max.getZ()) + 1;

        Box box = new Box(minX - camX, minY - camY, minZ - camZ, maxX - camX, maxY - camY, maxZ - camZ);
        
        // Get current matrices and vertex consumers from the render context
        net.minecraft.client.util.math.MatrixStack matrices = new net.minecraft.client.util.math.MatrixStack();
        net.minecraft.client.render.VertexConsumerProvider vertexConsumers = net.minecraft.client.MinecraftClient.getInstance().getBufferBuilders().getEntityVertexConsumers();
        
        // Render filled box with wireframe
        net.minecraft.client.render.VertexConsumer consumer = vertexConsumers.getBuffer(net.minecraft.client.render.RenderLayer.getLines());
        net.minecraft.client.render.WorldRenderer.drawBox(matrices, consumer, box, 0.0f, 1.0f, 0.0f, 0.5f);
        
        // Also draw filled translucent box
        net.minecraft.client.render.VertexConsumer fill = vertexConsumers.getBuffer(net.minecraft.client.render.RenderLayer.getTranslucent());
        net.minecraft.client.render.WorldRenderer.drawBox(matrices, fill, box, 0.0f, 1.0f, 0.0f, 0.15f);
    }
}