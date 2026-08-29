package com.voidclient.module.utility;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.*;

public class AutoToolModule extends Module {

    private final InventoryManager inventory = InventoryManager.getInstance();

    private int lastSwapSlot = -1;
    private int swapCooldown = 0;

    public AutoToolModule() {
        super("Auto Tool", "Automatically switch to the best tool for the block you're looking at", ModuleCategory.UTILITY);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("enabled", "Enabled", "Toggle auto tool", false));
        addSetting(ModuleSetting.toggle("swapBack", "Swap Back", "Return to previous slot after breaking", true));
        addSetting(ModuleSetting.number("swapDelay", "Swap Delay", "Ticks to wait before swapping back", 0, 20, 5));
        addSetting(ModuleSetting.toggle("onlyWhenMining", "Only When Mining", "Only swap when holding attack key", true));
        addSetting(ModuleSetting.dropdown("mode", "Mode", "Tool selection mode",
            new String[]{"Best Speed", "Best Durability", "Silk Touch", "Fortune"}, 0));
        addSetting(ModuleSetting.toggle("includeAxes", "Include Axes", "Use axes for logs/wood", true));
        addSetting(ModuleSetting.toggle("includeShovels", "Include Shovels", "Use shovels for dirt/gravel", true));
        addSetting(ModuleSetting.toggle("includePickaxes", "Include Pickaxes", "Use pickaxes for stone/ores", true));
        addSetting(ModuleSetting.toggle("includeHoes", "Include Hoes", "Use hoes for leaves/plants", false));
    }

    @Override
    protected void registerDependencies() {
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Auto Tool enabled");
        lastSwapSlot = -1;
        swapCooldown = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Auto Tool disabled");
        if (getToggle("swapBack") && lastSwapSlot >= 0) {
            var client = MinecraftClient.getInstance();
            if (client.player != null) {
                client.player.getInventory().selectedSlot = lastSwapSlot;
            }
        }
        lastSwapSlot = -1;
        swapCooldown = 0;
    }

    @Override
    public void onTick() {
        var client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) return;
        if (!getToggle("enabled")) return;
        if (swapCooldown > 0) { swapCooldown--; return; }

        if (getToggle("onlyWhenMining") && !client.options.attackKey.isPressed()) {
            if (getToggle("swapBack") && lastSwapSlot >= 0 && client.player.getInventory().selectedSlot != lastSwapSlot) {
                client.player.getInventory().selectedSlot = lastSwapSlot;
                lastSwapSlot = -1;
            }
            return;
        }

        BlockHitResult hit = (BlockHitResult) client.crosshairTarget;
        if (hit == null || hit.getType() != HitResult.Type.BLOCK) {
            if (getToggle("swapBack") && lastSwapSlot >= 0 && client.player.getInventory().selectedSlot != lastSwapSlot) {
                client.player.getInventory().selectedSlot = lastSwapSlot;
                lastSwapSlot = -1;
            }
            return;
        }

        BlockPos pos = hit.getBlockPos();
        BlockState state = client.world.getBlockState(pos);
        Block block = state.getBlock();

        if (block == Blocks.AIR) return;

        int bestSlot = findBestToolForBlock(state);
        if (bestSlot >= 0 && bestSlot != client.player.getInventory().selectedSlot) {
            if (lastSwapSlot == -1) {
                lastSwapSlot = client.player.getInventory().selectedSlot;
            }
            client.player.getInventory().selectedSlot = bestSlot;
            swapCooldown = getNumber("swapDelay");
        }
    }

    private int findBestToolForBlock(BlockState state) {
        var client = MinecraftClient.getInstance();
        if (client.player == null) return -1;

        int bestSlot = -1;
        float bestScore = 0f;

        for (int i = 0; i < 9; i++) {
            ItemStack stack = client.player.getInventory().getStack(i);
            if (stack.isEmpty()) continue;

            float speed = stack.getMiningSpeedMultiplier(state);
            if (speed <= 1f) continue;

            float score = calculateScore(stack, state, speed);
            if (score > bestScore) {
                bestScore = score;
                bestSlot = i;
            }
        }

        return bestSlot;
    }

    private float calculateScore(ItemStack stack, BlockState state, float baseSpeed) {
        String mode = getDropdown("mode");
        Item item = stack.getItem();
        float score = baseSpeed;

        switch (mode) {
            case "Best Speed" -> {
                score = baseSpeed;
            }
            case "Best Durability" -> {
                if (stack.isDamageable()) {
                    int remaining = stack.getMaxDamage() - stack.getDamage();
                    score = baseSpeed * (1f + remaining / 1000f);
                }
            }
            case "Silk Touch" -> {
                // Check for Silk Touch via tooltip/enchantment string (1.21.1+ compatible)
                String enchants = stack.getEnchantments().toString().toLowerCase();
                if (enchants.contains("silk_touch")) {
                    score = baseSpeed * 10f;
                }
            }
            case "Fortune" -> {
                // Check for Fortune via tooltip/enchantment string (1.21.1+ compatible)
                String enchants = stack.getEnchantments().toString().toLowerCase();
                if (enchants.contains("fortune")) {
                    score = baseSpeed * 1.5f;
                }
            }
        }

        String blockName = state.getBlock().toString().toLowerCase();
        
        if (isLogOrWood(blockName) && !getToggle("includeAxes")) score *= 0.1f;
        if (isDirtOrGravel(blockName) && !getToggle("includeShovels")) score *= 0.1f;
        if (isStoneOrOre(blockName) && !getToggle("includePickaxes")) score *= 0.1f;
        if (isLeafOrPlant(blockName) && !getToggle("includeHoes")) score *= 0.1f;

        return score;
    }

    private boolean isLogOrWood(String name) {
        return name.contains("log") || name.contains("wood") || name.contains("stem") ||
               name.contains("hyphae") || name.contains("bamboo") || name.contains("planks");
    }

    private boolean isDirtOrGravel(String name) {
        return name.contains("dirt") || name.contains("gravel") || name.contains("sand") ||
               name.contains("soul_soil") || name.contains("mycelium") || name.contains("podzol") ||
               name.contains("coarse_dirt") || name.contains("rooted_dirt");
    }

    private boolean isStoneOrOre(String name) {
        return name.contains("stone") || name.contains("ore") || name.contains("deepslate") ||
               name.contains("basalt") || name.contains("blackstone") || name.contains("end_stone") ||
               name.contains("quartz") || name.contains("ancient_debris") || name.contains("netherrack");
    }

    private boolean isLeafOrPlant(String name) {
        return name.contains("leaves") || name.contains("grass") || name.contains("fern") ||
               name.contains("flower") || name.contains("vine") || name.contains("kelp") ||
               name.contains("seagrass") || name.contains("crop") || name.contains("wheat");
    }
}