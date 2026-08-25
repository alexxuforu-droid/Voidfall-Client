package com.voidclient.module.farming;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.core.PathFinder;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.village.TradeOffer;
import net.minecraft.village.TradeOfferList;
import net.minecraft.village.VillagerProfession;
import net.minecraft.world.World;

import java.util.*;

public class VillagerTradeModule extends Module {

    private final PlayerController controller = PlayerController.getInstance();
    private final PathFinder pathFinder = PathFinder.getInstance();
    private final InventoryManager inventory = InventoryManager.getInstance();

    private int tradeCooldown = 0;
    private int tradesCompleted = 0;
    private int emeraldsSpent = 0;
    private int emeraldsGained = 0;

    private BlockPos farmCenter;
    private int farmRadius;
    private List<VillagerEntity> targetVillagers;
    private int currentVillagerIndex;
    private int currentTradeIndex;
    private BlockPos targetPos;
    private boolean movingToTarget = false;
    private boolean trading = false;
    private int tradeWaitTicks = 0;

    public VillagerTradeModule() {
        super("Villager Trade v2", "Automatically trade with villagers for profit", ModuleCategory.FARMING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("enabled", "Enabled", "Toggle villager trade", false));
        addSetting(ModuleSetting.number("farmRadius", "Farm Radius", "Radius to scan for villagers", 16, 128, 48));
        addSetting(ModuleSetting.dropdown("tradeMode", "Trade Mode", "Trading strategy",
            new String[]{"Buy", "Sell", "Both", "Restock"}, 2));
        addSetting(ModuleSetting.toggle("autoRestock", "Auto Restock", "Wait for villagers to restock", true));
        addSetting(ModuleSetting.number("maxPrice", "Max Price", "Maximum emeralds per trade", 1, 64, 32));
        addSetting(ModuleSetting.toggle("preferDiscounts", "Prefer Discounts", "Prioritize discounted trades", true));
        addSetting(ModuleSetting.toggle("collectItems", "Collect Items", "Pick up traded items", true));
        addSetting(ModuleSetting.number("tradeLimit", "Trade Limit", "Max trades per villager per cycle", 1, 16, 8));
        addSetting(ModuleSetting.dropdown("professionFilter", "Profession Filter", "Only trade with specific professions",
            new String[]{"All", "Librarian", "Farmer", "Armorer", "Weaponsmith", "Toolsmith", "Fletcher", "Cleric", "Leatherworker", "Fisherman", "Butcher", "Shepherd", "Cartographer", "Mason"}, 0));
    }

    @Override
    protected void registerDependencies() {
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Villager Trade v2 enabled");
        tradesCompleted = 0;
        emeraldsSpent = 0;
        emeraldsGained = 0;
        targetVillagers = new ArrayList<>();
        currentVillagerIndex = 0;
        currentTradeIndex = 0;
        trading = false;
        tradeWaitTicks = 0;

        if (player != null) {
            farmCenter = player.getBlockPos();
        }
        farmRadius = getNumber("farmRadius");
        scanForVillagers();
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Villager Trade v2 disabled. Trades: " + tradesCompleted + ", Emeralds: -" + emeraldsSpent + " +" + emeraldsGained);
        controller.stop();
        pathFinder.stopPathing();
        targetVillagers.clear();
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (!getToggle("enabled")) return;
        if (tradeCooldown > 0) { tradeCooldown--; return; }
        if (farmCenter == null) return;

        if (trading) {
            tradeWaitTicks++;
            if (tradeWaitTicks > 60) {
                trading = false;
                tradeWaitTicks = 0;
                tradeCooldown = 20;
            }
            return;
        }

        if (currentVillagerIndex >= targetVillagers.size()) {
            // Cycle complete
            currentVillagerIndex = 0;
            currentTradeIndex = 0;
            scanForVillagers();
            tradeCooldown = 400;
            return;
        }

        VillagerEntity villager = targetVillagers.get(currentVillagerIndex);
        if (villager == null || !villager.isAlive()) {
            currentVillagerIndex++;
            currentTradeIndex = 0;
            return;
        }

        processVillager(villager);
    }

    private void scanForVillagers() {
        World world = player.getWorld();
        if (world == null) return;

        targetVillagers.clear();
        int radius = getNumber("farmRadius");
        BlockPos center = farmCenter;

        Box box = new Box(
            center.getX() - radius, center.getY() - 8, center.getZ() - radius,
            center.getX() + radius, center.getY() + 8, center.getZ() + radius
        );

        String professionFilter = getDropdown("professionFilter");

        for (Entity entity : world.getOtherEntities(player, box, e -> e.isAlive())) {
            if (entity instanceof VillagerEntity villager) {
                if (professionFilter.equals("All") || matchesProfession(villager, professionFilter)) {
                    targetVillagers.add(villager);
                }
            }
        }

        targetVillagers.sort(Comparator.comparingDouble(e -> e.squaredDistanceTo(player)));
        currentVillagerIndex = 0;
        VoidClientMod.LOGGER.info("Found " + targetVillagers.size() + " target villagers");
    }

    private boolean matchesProfession(VillagerEntity villager, String filter) {
        VillagerProfession profession = villager.getVillagerData().getProfession();
        // Use toString() as fallback
        String professionName = profession.toString().toLowerCase();
        return professionName.contains(filter.toLowerCase());
    }

    private void processVillager(VillagerEntity villager) {
        double distSq = player.squaredDistanceTo(villager);
        if (distSq > 9) {
            if (!movingToTarget || !targetPos.equals(villager.getBlockPos())) {
                targetPos = villager.getBlockPos();
                pathFinder.findPath(player.getBlockPos(), villager.getBlockPos());
                movingToTarget = true;
            }
            return;
        }

        movingToTarget = false;

        // Open trading screen
        controller.lookAtBlock(villager.getBlockPos());
        controller.interactEntity(villager);

        var client = MinecraftClient.getInstance();
        if (client.interactionManager != null) {
            client.interactionManager.interactEntity(player, villager, Hand.MAIN_HAND);
            player.swingHand(Hand.MAIN_HAND);
        }

        trading = true;
        tradeWaitTicks = 0;

        // Process trades
        TradeOfferList offers = villager.getOffers();
        if (offers != null && !offers.isEmpty()) {
            String mode = getDropdown("tradeMode");
            int tradesThisVillager = 0;

            for (int i = 0; i < offers.size() && tradesThisVillager < getNumber("tradeLimit"); i++) {
                TradeOffer offer = offers.get(i);
                if (offer.isDisabled()) continue;

                if (shouldTrade(offer, mode)) {
                    // Simulate trade - in reality would need screen handler
                    if (executeTrade(offer)) {
                        tradesCompleted++;
                        tradesThisVillager++;
                        // Note: TradedItem API varies by version, skipping detailed tracking
                    }
                }
            }
        }

        currentVillagerIndex++;
        currentTradeIndex = 0;
    }

    private boolean shouldTrade(TradeOffer offer, String mode) {
        // Simplified trade logic - in reality would check TradedItem contents
        // TradedItem API varies by version, so we use basic checks
        if (mode.equals("Restock") && !offer.isDisabled()) return false;

        // Price multiplier check for discounts
        if (getToggle("preferDiscounts") && offer.getPriceMultiplier() > 0.1f) {
            return false;
        }

        // Max price check (simplified)
        if (offer.getPriceMultiplier() > getNumber("maxPrice") * 0.1f) {
            return false;
        }

        return true;
    }

    private boolean executeTrade(TradeOffer offer) {
        // In a real implementation, this would interact with the trading screen
        // For now, return true to simulate success
        return true;
    }

    public int getTradesCompleted() { return tradesCompleted; }
    public int getEmeraldsSpent() { return emeraldsSpent; }
    public int getEmeraldsGained() { return emeraldsGained; }
    public int getVillagerCount() { return targetVillagers.size(); }
}