package com.voidclient.mixin;

import com.voidclient.build.WandSelection;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(net.minecraft.client.network.ClientPlayerInteractionManager.class)
public class PlayerControllerMixin {

    // 7.0.0 P0.4 (S7): the fast-break gates are GONE. Both breaking
    // progress methods were dead code gated on a module that has never
    // existed in the registry (getModule returned null, every branch
    // short-circuited). InstantMine's honest path is its packet queue;
    // the mixin claimed to be its backing and lied. What remains is the
    // wand selection logic (P3.4), which is live.

    @Inject(method = "updateBlockBreakingProgress", at = @At("HEAD"), cancellable = true)
    private void onUpdateBlockBreakingProgress(net.minecraft.util.math.BlockPos pos, net.minecraft.util.math.Direction direction, CallbackInfoReturnable<Boolean> cir) {
        // P3.4: the wand never breaks blocks — holding it and left-clicking
        // selects corner A instead.
        if (WandSelection.isHoldingWand()) {
            String status = WandSelection.getInstance().onWandLeftClick();
            if (status != null) { notify(status); wandTick(); }
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "attackBlock", at = @At("HEAD"), cancellable = true)
    private void onAttackBlock(net.minecraft.util.math.BlockPos pos, net.minecraft.util.math.Direction direction, CallbackInfoReturnable<Boolean> cir) {
        // P3.4: wand left-click selects corner A; cancel the block attack.
        if (WandSelection.isHoldingWand()) {
            String status = WandSelection.getInstance().onWandLeftClick();
            if (status != null) { notify(status); wandTick(); }
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "interactBlock", at = @At("HEAD"), cancellable = true)
    private void onInteractBlock(ClientPlayerEntity player, Hand hand, BlockHitResult hitResult,
                                 CallbackInfoReturnable<net.minecraft.util.ActionResult> cir) {
        // P3.4: wand right-click selects corner B; cancel the interaction.
        if (WandSelection.isHoldingWand()) {
            String status = WandSelection.getInstance().onWandRightClick();
            if (status != null) { notify(status); wandTick(); }
            cir.setReturnValue(net.minecraft.util.ActionResult.SUCCESS);
        }
    }

    /** P4.5: the wand-select tick on every selection change. */
    private static void wandTick() {
        try {
            com.voidclient.ui.sound.SoundManager.getInstance().playWandSelect();
        } catch (Throwable ignored) {}
    }

    private static void notify(String message) {
        try {
            var mc = net.minecraft.client.MinecraftClient.getInstance();
            if (mc != null && mc.player != null) {
                mc.player.sendMessage(net.minecraft.text.Text.of("\u00a7b[Wand] \u00a7f" + message), false);
            }
        } catch (Throwable ignored) {}
    }
}
