package com.voidclient.module.mining;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.screen.MerchantScreenHandler;
import net.minecraft.village.TradeOffer;

public class AutoTradeModule extends Module {
    private int cooldown = 0;

    public AutoTradeModule() {
        super("Auto Trade", "Villager trading automation: parse offers, score, execute", ModuleCategory.MINING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("priority", "Priority", "Trade priority", new String[]{"Emerald->Diamond", "Emerald->Iron", "Crop->Emerald"}, 0));
        addSetting(ModuleSetting.number("batchDelay", "Batch Delay", "Ticks between batches (restock)", 20, 60, 40));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Auto Trade enabled"); cooldown=0; }

    @Override
    public void onDisable() {}

    @Override
    public void onTick() {
        if (player == null || client.world == null) return;
        if (cooldown>0){cooldown--; return;}
        // Find nearest villager
        var villagers = client.world.getEntitiesByClass(VillagerEntity.class, player.getBoundingBox().expand(4), e->e.isAlive());
        if (villagers.isEmpty()) return;
        VillagerEntity villager = villagers.get(0);
        // Open trading screen if not already
        if (!(player.currentScreenHandler instanceof MerchantScreenHandler)) {
            // Interact
            if (client.interactionManager != null) {
                client.interactionManager.interactEntity(player, villager, net.minecraft.util.Hand.MAIN_HAND);
            }
            cooldown = 20;
            return;
        }
        MerchantScreenHandler handler = (MerchantScreenHandler) player.currentScreenHandler;
        var offers = handler.getRecipes();
        if (offers.isEmpty()) return;
        // Score trades: value_ratio = output_value / input_cost
        TradeOffer best = null;
        double bestRatio = -1;
        for (TradeOffer offer : offers) {
            if (offer.isDisabled()) continue;
            double ratio = scoreOffer(offer);
            if (ratio > bestRatio) { bestRatio = ratio; best = offer; }
        }
        if (best != null) {
            int index = offers.indexOf(best);
            handler.setRecipeIndex(index);
            // Fill input via QUICK_MOVE
            // Simplified: click trade slot, then quick move input
            if (client.interactionManager != null) {
                client.interactionManager.clickSlot(handler.syncId, 0, 0, net.minecraft.screen.slot.SlotActionType.QUICK_MOVE, player);
                client.interactionManager.clickSlot(handler.syncId, 1, 0, net.minecraft.screen.slot.SlotActionType.QUICK_MOVE, player);
                client.interactionManager.clickSlot(handler.syncId, 2, 0, net.minecraft.screen.slot.SlotActionType.QUICK_MOVE, player);
            }
            cooldown = getNumber("batchDelay");
            VoidClientMod.LOGGER.info("Traded: " + best.getSellItem().getItem().toString() + " ratio " + bestRatio);
        }
    }

    private double scoreOffer(TradeOffer offer) {
        // Priority: emerald->diamond > emerald->iron > crop->emerald
        String sell = offer.getSellItem().getItem().toString().toLowerCase();
        String buy1 = offer.getOriginalFirstBuyItem().getItem().toString().toLowerCase();
        int cost = offer.getOriginalFirstBuyItem().getCount();
        if (sell.contains("diamond") && buy1.contains("emerald")) return 100.0 / cost;
        if (sell.contains("iron") && buy1.contains("emerald")) return 50.0 / cost;
        if (buy1.contains("emerald") && sell.contains("emerald")) { // crop -> emerald
            // Lower cost better
            return 30.0 / cost;
        }
        return 1.0 / cost;
    }
}
