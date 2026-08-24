package com.voidclient.module.storage;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.util.math.BlockPos;

import java.util.*;

public class StorageMonitorModule extends Module {
    private final Map<BlockPos, List<String>> cache = new HashMap<>();

    public StorageMonitorModule() {
        super("Storage Monitor", "Dashboard showing contents of all known containers within range, searchable", ModuleCategory.STORAGE);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("range", "Range", "Scan range", 8, 32, 16));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Storage Monitor enabled"); }

    @Override
    public void onDisable() {}

    @Override
    public void onTick() {
        if (player == null || client.world == null) return;
        if (tickCounter % 40 != 0) return;
        int range = getNumber("range");
        var chests = com.voidclient.core.WorldScanner.getInstance().findBlocksCached(player.getBlockPos(), range, net.minecraft.block.Blocks.CHEST, net.minecraft.block.Blocks.BARREL, net.minecraft.block.Blocks.SHULKER_BOX);
        cache.clear();
        for (BlockPos pos : chests) {
            BlockEntity be = client.world.getBlockEntity(pos);
            if (be instanceof ChestBlockEntity chest) {
                List<String> items = new ArrayList<>();
                for (int i=0;i<chest.size();i++) {
                    var stack = chest.getStack(i);
                    if (!stack.isEmpty()) items.add(stack.getCount() + "x " + net.minecraft.registry.Registries.ITEM.getId(stack.getItem()).getPath());
                }
                cache.put(pos, items);
            }
        }
        if (tickCounter % 200 == 0 && !cache.isEmpty()) {
            VoidClientMod.LOGGER.info("Storage Monitor: " + cache.size() + " containers within " + range);
        }
    }

    public Map<BlockPos, List<String>> getCache() { return Collections.unmodifiableMap(cache); }
}
