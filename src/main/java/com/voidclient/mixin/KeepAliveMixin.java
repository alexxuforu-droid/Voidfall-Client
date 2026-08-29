package com.voidclient.mixin;

import net.minecraft.network.packet.c2s.common.KeepAliveC2SPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeepAliveC2SPacket.class)
public class KeepAliveMixin {

    @Inject(method = "<init>", at = @At("RETURN"))
    private void onInit(long id, CallbackInfo ci) {
        // KeepAlive spoofing logic would go here
    }
}