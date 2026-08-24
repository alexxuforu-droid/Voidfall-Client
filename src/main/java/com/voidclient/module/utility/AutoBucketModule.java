package com.voidclient.module.utility;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;

/**
 * Auto Bucket - Auto water bucket clutch and lava collection.
 */
public class AutoBucketModule extends Module {

    private InventoryManager inventory;
    private int cooldown = 0;
    private int uses = 0;

    public AutoBucketModule() {
        super("Auto Bucket", "Auto water bucket clutch and lava collection", ModuleCategory.UTILITY);
        inventory = InventoryManager.getInstance();
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("waterClutch", "Water Clutch", "Place water when falling into lava", true));
        addSetting(ModuleSetting.toggle("collectLava", "Collect Lava", "Pick up lava source blocks", false));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Auto Bucket enabled");
        cooldown = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Auto Bucket disabled. Uses: " + uses);
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (cooldown > 0) { cooldown--; return; }

        if (getToggle("waterClutch") && inventory.hasItem(Items.WATER_BUCKET)) {
            boolean inLava = player.isInLava();
            boolean falling = player.getVelocity().y < -0.5 && player.fallDistance > 3;

            if (inLava || falling) {
                inventory.swapToItem(Items.WATER_BUCKET);
                var client = net.minecraft.client.MinecraftClient.getInstance();
                if (client.interactionManager != null) {
                    client.interactionManager.interactItem(player, Hand.MAIN_HAND);
                }
                uses++;
                cooldown = 20;
            }
        }

        if (getToggle("collectLava") && inventory.hasItem(Items.BUCKET)) {
            var target = player.raycast(5, 0, false);
            if (target.getType() == HitResult.Type.BLOCK && target instanceof BlockHitResult blockHit) {
                var blockPos = blockHit.getBlockPos();
                if (player.getWorld().getBlockState(blockPos).isOf(net.minecraft.block.Blocks.LAVA)) {
                    inventory.swapToItem(Items.BUCKET);
                    var client = net.minecraft.client.MinecraftClient.getInstance();
                    if (client.interactionManager != null) {
                        client.interactionManager.interactBlock(player, Hand.MAIN_HAND, blockHit);
                    }
                    uses++;
                    cooldown = 10;
                }
            }
        }
    }
}
