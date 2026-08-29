package com.voidclient.mixin;

import com.voidclient.module.ModuleManager;
import com.voidclient.module.combat.HitBoxModule;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Box;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public class LivingEntityMixin {

    @Inject(method = "getBoundingBox", at = @At("RETURN"), cancellable = true)
    private void onGetBoundingBox(CallbackInfoReturnable<Box> cir) {
        try {
            LivingEntity self = (LivingEntity)(Object)this;
            var module = ModuleManager.getInstance().getModule("HitBox");
            if (module != null && module.isEnabled() && self != net.minecraft.client.MinecraftClient.getInstance().player) {
                HitBoxModule hb = (HitBoxModule) module;
                if (hb.shouldExpand(self)) {
                    var box = cir.getReturnValue();
                    if (box != null) {
                        double expansion = (hb.getExpand() - 1.0) * 0.5;
                        cir.setReturnValue(box.expand(expansion));
                    }
                }
            }
        } catch (Exception ignored) {}
    }

    @Inject(method = "getDimensions", at = @At("RETURN"), cancellable = true)
    private void onGetDimensions(net.minecraft.entity.EntityPose pose, CallbackInfoReturnable<net.minecraft.entity.EntityDimensions> cir) {
        try {
            LivingEntity self = (LivingEntity)(Object)this;
            var module = ModuleManager.getInstance().getModule("HitBox");
            if (module != null && module.isEnabled() && self != net.minecraft.client.MinecraftClient.getInstance().player) {
                HitBoxModule hb = (HitBoxModule) module;
                if (hb.shouldExpand(self)) {
                    var dims = cir.getReturnValue();
                    if (dims != null) {
                        cir.setReturnValue(dims.scaled(hb.getExpand()));
                    }
                }
            }
        } catch (Exception ignored) {}
    }
}