package com.voidclient.mixin;

import com.voidclient.module.ModuleManager;
import com.voidclient.module.combat.ReachModule;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerEntity.class)
public class PlayerEntityMixin {

    @Inject(method = "getBlockInteractionRange", at = @At("RETURN"), cancellable = true)
    private void onGetBlockInteractionRange(CallbackInfoReturnable<Double> cir) {
        try {
            ReachModule module = (ReachModule) ModuleManager.getInstance().getModule("Reach");
            if (module != null && module.isEnabled() && !module.getToggle("onlyCombat")) {
                cir.setReturnValue(module.getReach());
            }
        } catch (Exception ignored) {}
    }

    @Inject(method = "getEntityInteractionRange", at = @At("RETURN"), cancellable = true)
    private void onGetEntityInteractionRange(CallbackInfoReturnable<Double> cir) {
        try {
            ReachModule module = (ReachModule) ModuleManager.getInstance().getModule("Reach");
            if (module != null && module.isEnabled()) {
                cir.setReturnValue(module.getReach());
            }
        } catch (Exception ignored) {}
    }
}