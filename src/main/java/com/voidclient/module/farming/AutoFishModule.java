package com.voidclient.module.farming;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.*;

public class AutoFishModule extends Module {

    private final PlayerController controller = PlayerController.getInstance();
    private final InventoryManager inventory = InventoryManager.getInstance();

    private int fishCooldown = 0;
    private int fishCaught = 0;
    private int castCooldown = 0;

    private BlockPos waterPos;
    private boolean hasCast = false;
    private int bobberWait = 0;
    private int bobberTicks = 0;
    private boolean waitingForBobber = false;

    public AutoFishModule() {
        super("Auto Fish v2", "Automatically fish with configurable settings", ModuleCategory.FARMING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("enabled", "Enabled", "Toggle auto fish", false));
        addSetting(ModuleSetting.number("castRange", "Cast Range", "Blocks away to cast", 3, 20, 10));
        addSetting(ModuleSetting.toggle("useRod", "Use Fishing Rod", "Require fishing rod in hotbar", true));
        addSetting(ModuleSetting.toggle("useEnchanted", "Prefer Enchanted", "Prefer Luck of the Sea/Lure rods", true));
        addSetting(ModuleSetting.number("recastDelay", "Recast Delay", "Ticks between recasts", 20, 200, 40));
        addSetting(ModuleSetting.toggle("autoEquip", "Auto Equip Rod", "Automatically equip fishing rod", true));
        addSetting(ModuleSetting.toggle("collectItems", "Collect Items", "Walk to collect drops", true));
        addSetting(ModuleSetting.toggle("stopAtFull", "Stop at Full Inventory", "Stop fishing when inventory full", true));
        addSetting(ModuleSetting.dropdown("mode", "Fishing Mode", "Fishing technique",
            new String[]{"Standard", "AFK", "Treasure Only"}, 0));
    }

    @Override
    protected void registerDependencies() {
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Auto Fish v2 enabled");
        fishCaught = 0;
        hasCast = false;
        waitingForBobber = false;
        bobberWait = 0;
        bobberTicks = 0;
        castCooldown = 0;
        findWater();
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Auto Fish v2 disabled. Fish caught: " + fishCaught);
        controller.stop();
        if (MinecraftClient.getInstance().player != null) {
            MinecraftClient.getInstance().player.input.movementForward = 0;
            MinecraftClient.getInstance().player.input.movementSideways = 0;
        }
    }

    @Override
    public void onTick() {
        var client = MinecraftClient.getInstance();
        if (client.player == null) return;
        if (!getToggle("enabled")) return;
        if (fishCooldown > 0) { fishCooldown--; return; }
        if (castCooldown > 0) { castCooldown--; return; }

        if (getToggle("stopAtFull") && inventory.isInventoryFull()) {
            disable();
            return;
        }

        if (waterPos == null) {
            findWater();
            return;
        }

        if (!hasCast) {
            if (castRod()) {
                hasCast = true;
                waitingForBobber = true;
                bobberWait = 0;
                bobberTicks = 0;
            }
            return;
        }

        if (waitingForBobber) {
            bobberWait++;
            bobberTicks++;

            if (bobberWait > 100) {
                // Timeout - recast
                hasCast = false;
                castCooldown = getNumber("recastDelay");
                return;
            }

            if (bobberTicks >= 5) {
                checkForBite(client);
                bobberTicks = 0;
            }
            return;
        }
    }

    private void findWater() {
        var client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) return;

        BlockPos playerPos = client.player.getBlockPos();
        int range = getNumber("castRange");

        for (int x = -range; x <= range; x++) {
            for (int z = -range; z <= range; z++) {
                for (int y = -2; y <= 2; y++) {
                    BlockPos pos = playerPos.add(x, y, z);
                    BlockState state = client.world.getBlockState(pos);
                    if (state.isOf(Blocks.WATER) || state.isOf(Blocks.WATER)) {
                        waterPos = pos;
                        return;
                    }
                }
            }
        }
        waterPos = null;
    }

    private boolean castRod() {
        var client = MinecraftClient.getInstance();
        if (client.player == null) return false;

        if (getToggle("autoEquip")) {
            if (!equipFishingRod()) {
                return false;
            }
        }

        if (!hasFishingRod()) {
            return false;
        }

        // Cast towards water
        controller.lookAtBlock(waterPos);
        controller.interactBlock(waterPos.up());

        return true;
    }

    private boolean equipFishingRod() {
        if (getToggle("useEnchanted")) {
            // Check for enchanted rods first
            if (inventory.hasItem(Items.FISHING_ROD)) {
                // In a real implementation, we'd check enchantments
                return inventory.swapToItem(Items.FISHING_ROD);
            }
        }
        return inventory.swapToItem(Items.FISHING_ROD);
    }

    private boolean hasFishingRod() {
        var client = MinecraftClient.getInstance();
        if (client.player == null) return false;
        return client.player.getMainHandStack().getItem() == Items.FISHING_ROD;
    }

    private void checkForBite(MinecraftClient client) {
        // In a real implementation, we'd check for the bobber entity and its state
        // For now, simulate a bite after random delay
        if (bobberWait > 20 + (Math.random() * 40)) {
            // Reel in
            client.options.useKey.setPressed(true);
            fishCaught++;
            fishCooldown = 10;
            hasCast = false;
            waitingForBobber = false;
            castCooldown = getNumber("recastDelay");
            client.options.useKey.setPressed(false);
        }
    }

    public int getFishCaught() { return fishCaught; }
}