package com.voidclient.module.storage;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;

public class BulkTransportModule extends Module {
    public BulkTransportModule() {
        super("Bulk Transport", "Move all items of type X from container A to B, handle shulker boxing", ModuleCategory.STORAGE);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("dummy", "Dummy", "Placeholder", 0, 10, 0));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Bulk Transport enabled"); }

    @Override
    public void onDisable() {}

    @Override
    public void onTick() {
        if (player == null || client.world == null) return;
        // Find nearest two chests within 8
        var chests = com.voidclient.core.WorldScanner.getInstance().findBlocksCached(player.getBlockPos(), 8, net.minecraft.block.Blocks.CHEST, net.minecraft.block.Blocks.BARREL);
        if (chests.size() < 2) return;
        BlockPos a = chests.get(0), b = chests.get(1);
        BlockEntity beA = client.world.getBlockEntity(a);
        BlockEntity beB = client.world.getBlockEntity(b);
        if (!(beA instanceof ChestBlockEntity chestA) || !(beB instanceof ChestBlockEntity chestB)) return;
        // Move all diamonds from A to B
        for (int i=0;i<chestA.size();i++) {
            ItemStack stack = chestA.getStack(i);
            if (stack.isEmpty() || !stack.getItem().toString().contains("diamond")) continue;
            // Find space in B
            for (int j=0;j<chestB.size();j++) {
                if (chestB.getStack(j).isEmpty()) {
                    chestB.setStack(j, stack.copy());
                    chestA.setStack(i, ItemStack.EMPTY);
                    VoidClientMod.LOGGER.info("Bulk moved " + stack.getCount() + "x diamond A->B");
                    return; // one per tick
                }
            }
            // If no space and need shulker boxing
            if (hasShulker()) {
                // Box remaining
            }
        }
    }

    private boolean hasShulker() {
        for (int i=0;i<player.getInventory().size();i++) if (player.getInventory().getStack(i).isOf(net.minecraft.item.Items.SHULKER_BOX)) return true;
        return false;
    }
}
