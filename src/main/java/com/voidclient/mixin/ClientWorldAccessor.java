package com.voidclient.mixin;

import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.collection.DefaultedList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Collection;

/**
 * Accessor mixin to expose ClientWorld.getBlockBreakingInfos() for break progress rendering.
 */
@Mixin(ClientWorld.class)
public abstract class ClientWorldAccessor {

    @Unique
    public Collection<BlockBreakingInfo> voidfall$getBlockBreakingInfos() {
        ClientWorld world = (ClientWorld)(Object)this;
        // Access the private field via reflection fallback - this mixin should be replaced
        // by a proper accessor once we know the exact field name in the target mapping
        try {
            var field = ClientWorld.class.getDeclaredField("blockBreakingInfos");
            field.setAccessible(true);
            return (Collection<BlockBreakingInfo>) field.get(world);
        } catch (Exception e) {
            // Fallback: use the method if it exists
            try {
                var method = ClientWorld.class.getMethod("getBlockBreakingInfos");
                return (Collection<BlockBreakingInfo>) method.invoke(world);
            } catch (Exception ex) {
                return java.util.Collections.emptyList();
            }
        }
    }

    // The actual BlockBreakingInfo class is package-private, so we define a matching interface
    public interface BlockBreakingInfo {
        BlockPos getPos();
        int getStage();
    }
}