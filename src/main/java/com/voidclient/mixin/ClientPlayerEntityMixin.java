package com.voidclient.mixin;

import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ClientPlayerEntity.class)
public class ClientPlayerEntityMixin {
    // Tick handling is done via Fabric API ClientTickEvents in VoidClientMod
    // This mixin class exists for potential future use (e.g., chat interception)
}
