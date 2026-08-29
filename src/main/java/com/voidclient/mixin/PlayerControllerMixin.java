package com.voidclient.mixin;

import com.voidclient.core.MixinAccessor;
import com.voidclient.module.ModuleManager;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientPlayerInteractionManager.class)
public class PlayerControllerMixin {

    @Inject(method = "updateBlockBreakingProgress", at = @At("HEAD"), cancellable = true)
    private void onUpdateBlockBreakingProgress(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir) {
        try {
            var module = ModuleManager.getInstance().getModule("FastBreak");
            if (module != null && module.isEnabled()) {
                var mc = net.minecraft.client.MinecraftClient.getInstance();
                if (mc.player != null && mc.interactionManager != null) {
                    MixinAccessor.setField(mc.interactionManager, "currentBreakingProgress", 1.0f);
                    cir.setReturnValue(true);
                }
            }
        } catch (Exception ignored) {}
    }

    @Inject(method = "attackBlock", at = @At("HEAD"), cancellable = true)
    private void onAttackBlock(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir) {
        try {
            var module = ModuleManager.getInstance().getModule("FastBreak");
            if (module != null && module.isEnabled()) {
                var mc = net.minecraft.client.MinecraftClient.getInstance();
                if (mc.player != null && mc.interactionManager != null) {
                    MixinAccessor.setField(mc.interactionManager, "currentBreakingProgress", 1.0f);
                    mc.interactionManager.updateBlockBreakingProgress(pos, direction);
                    cir.setReturnValue(true);
                }
            }
        } catch (Exception ignored) {}
    }
}