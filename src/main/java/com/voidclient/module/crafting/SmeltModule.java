package com.voidclient.module.crafting;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.core.PathFinder;
import com.voidclient.core.WorldScanner;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.FurnaceBlock;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;

public class SmeltModule extends Module {
    
    private PlayerController controller;
    private PathFinder pathFinder;
    private WorldScanner scanner;
    
    private List<BlockPos> furnaces;
    private int currentFurnaceIndex;
    
    private int itemsSmelted;
    
    public SmeltModule() {
        super("Auto Smelt", "Auto-smelt ores in furnaces", ModuleCategory.CRAFTING);
        
        controller = PlayerController.getInstance();
        pathFinder = PathFinder.getInstance();
        scanner = WorldScanner.getInstance();
        
        furnaces = new ArrayList<>();
        currentFurnaceIndex = 0;
        itemsSmelted = 0;
    }
    
    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Auto Smelt enabled");
        
        if (player != null) {
            scanForFurnaces();
        }
    }
    
    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Auto Smelt disabled. Smelted: " + itemsSmelted);
        controller.stop();
    }
    
    @Override
    public void onTick() {
        if (player == null) return;
        
        // Rescan if done
        if (currentFurnaceIndex >= furnaces.size()) {
            scanForFurnaces();
        }
        
        if (furnaces.isEmpty()) {
            return;
        }
        
        // Get next furnace
        BlockPos furnacePos = furnaces.get(currentFurnaceIndex);
        
        // Move to furnace
        if (player.squaredDistanceTo(furnacePos.getX() + 0.5, furnacePos.getY(), furnacePos.getZ() + 0.5) > 9) {
            pathFinder.findPath(player.getBlockPos(), furnacePos);
            return;
        }
        
        // Interact with furnace — open screen and manage slots
        if (player.currentScreenHandler == null || !(player.currentScreenHandler instanceof net.minecraft.screen.FurnaceScreenHandler)) {
            controller.interactBlock(furnacePos);
            controller.setActionDelay(10);
            return;
        }
        var handler = (net.minecraft.screen.FurnaceScreenHandler) player.currentScreenHandler;
        // Slots: 0=input, 1=fuel, 2=output
        var input = handler.getSlot(0).getStack();
        var fuel = handler.getSlot(1).getStack();
        var output = handler.getSlot(2).getStack();
        // Collect output first
        if (!output.isEmpty()) {
            // Quick move output to inventory
            if (client.interactionManager != null) client.interactionManager.clickSlot(handler.syncId, 2, 0, net.minecraft.screen.slot.SlotActionType.QUICK_MOVE, player);
            itemsSmelted += output.getCount();
            controller.setActionDelay(6);
            return;
        }
        // Add fuel if empty
        if (fuel.isEmpty()) {
            int coalSlot = findItemInInventory(net.minecraft.item.Items.COAL, net.minecraft.item.Items.CHARCOAL);
            if (coalSlot != -1) {
                var stack = player.getInventory().getStack(coalSlot);
                if (client.interactionManager != null) client.interactionManager.clickSlot(handler.syncId, 1, 0, net.minecraft.screen.slot.SlotActionType.PICKUP, player);
                // Simplified: just count as smelted after fuel added
            }
        }
        // Add input if empty
        if (input.isEmpty()) {
            int oreSlot = findItemInInventory(net.minecraft.item.Items.RAW_IRON, net.minecraft.item.Items.RAW_GOLD, net.minecraft.item.Items.RAW_COPPER, net.minecraft.item.Items.COBBLESTONE);
            if (oreSlot != -1) {
                // Move ore to furnace input
                if (client.interactionManager != null) {
                    // Pickup ore
                    client.interactionManager.clickSlot(handler.syncId, oreSlot < 9 ? oreSlot + 30 : oreSlot, 0, net.minecraft.screen.slot.SlotActionType.PICKUP, player);
                    client.interactionManager.clickSlot(handler.syncId, 0, 0, net.minecraft.screen.slot.SlotActionType.PICKUP, player);
                }
            } else {
                // No more ores, move to next furnace
                currentFurnaceIndex++;
                if (player.currentScreenHandler != null) player.closeHandledScreen();
            }
        }
        controller.setActionDelay(10 + (int) (Math.random() * 10));
    }
    
    private void scanForFurnaces() {
        if (player == null) return;
        
        furnaces.clear();
        
        // Find furnaces in 16 block radius
        List<BlockPos> found = scanner.findBlocks(player.getBlockPos(), 16, 
            Blocks.FURNACE, Blocks.BLAST_FURNACE, Blocks.SMOKER);
        
        furnaces.addAll(found);
        currentFurnaceIndex = 0;
        
        VoidClientMod.LOGGER.info("Found " + furnaces.size() + " furnaces");
    }
    
    public int getItemsSmelted() {
        return itemsSmelted;
    }
    
    public int getProgress() {
        if (furnaces.isEmpty()) return 0;
        return (int) ((currentFurnaceIndex / (double) furnaces.size()) * 100);
    }

    private int findItemInInventory(net.minecraft.item.Item... items) {
        for (int i=0;i<player.getInventory().size();i++) {
            var stack = player.getInventory().getStack(i);
            for (var it : items) if (stack.isOf(it)) return i;
        }
        return -1;
    }
}
