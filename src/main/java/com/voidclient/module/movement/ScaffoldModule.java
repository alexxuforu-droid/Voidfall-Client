package com.voidclient.module.movement;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.BlockItem;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

public class ScaffoldModule extends Module {

    public ScaffoldModule() {
        super("Scaffold", "Auto-place blocks under your feet while walking", ModuleCategory.MOVEMENT);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("mode", "Mode", "Placement strategy",
            new String[]{"Normal", "Expand", "Tower"}, 0));
        addSetting(ModuleSetting.number("radius", "Radius", "Lookahead distance in blocks", 1, 5, 1));
        addSetting(ModuleSetting.toggle("tower", "Tower", "Auto-place under feet when jumping to gain height", true));
        addSetting(ModuleSetting.toggle("rotate", "Rotate", "Server-side rotation toward placement target", false));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Scaffold enabled");
    }

    @Override
    public void onDisable() {
    }

    @Override
    public void onTick() {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity player = mc.player;
        if (player == null || mc.world == null) return;
        if (player.isOnGround()) return;

        BlockPos under = player.getBlockPos().down();
        BlockState state = mc.world.getBlockState(under);
        if (!state.isAir()) return;

        int slot = findBlockSlot(mc);
        if (slot == -1) return;
        if (player.getInventory().selectedSlot != slot) {
            player.getInventory().selectedSlot = slot;
        }

        // Aim raycast at the placement target.
        Vec3d hit = Vec3d.ofCenter(under).add(0, 1, 0);
        BlockHitResult bhr = new BlockHitResult(hit, Direction.UP, under, false);

        // Place block via interaction manager.
        mc.interactionManager.interactBlock(player, Hand.MAIN_HAND, bhr);
    }

    private int findBlockSlot(MinecraftClient mc) {
        var inv = mc.player.getInventory();
        for (int i = 0; i < 9; i++) {
            ItemStack stack = inv.getStack(i);
            if (stack.isEmpty()) continue;
            if (stack.getItem() instanceof BlockItem) {
                return i;
            }
        }
        return -1;
    }
}