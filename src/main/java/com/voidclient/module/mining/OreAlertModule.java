package com.voidclient.module.mining;

import com.voidclient.VoidClientMod;
import com.voidclient.core.WorldScanner;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Blocks;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;

import java.util.*;

public class OreAlertModule extends Module {
    private final Map<Long, Long> alertedVeins = new HashMap<>();
    private int cooldown = 0;

    public OreAlertModule() {
        super("Ore Alert", "Sound+HUD notification for valuable ores within 16 blocks", ModuleCategory.MINING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("diamond", "Diamond", "Alert for diamonds", true));
        addSetting(ModuleSetting.toggle("ancientDebris", "Ancient Debris", "Alert for debris", true));
        addSetting(ModuleSetting.toggle("emerald", "Emerald", "Alert for emeralds", true));
        addSetting(ModuleSetting.toggle("gold", "Gold", "Alert for gold", false));
        addSetting(ModuleSetting.number("range", "Range", "Scan range", 8, 24, 16));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Ore Alert enabled"); }

    @Override
    public void onDisable() {}

    @Override
    public void onTick() {
        if (player == null || client.world == null) return;
        if (cooldown > 0) { cooldown--; return; }
        cooldown = 20; // 1s
        int range = getNumber("range");
        List<BlockPos> found = new ArrayList<>();
        if (getToggle("diamond")) found.addAll(WorldScanner.getInstance().findBlocksCached(player.getBlockPos(), range, Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE));
        if (getToggle("ancientDebris")) found.addAll(WorldScanner.getInstance().findBlocksCached(player.getBlockPos(), range, Blocks.ANCIENT_DEBRIS));
        if (getToggle("emerald")) found.addAll(WorldScanner.getInstance().findBlocksCached(player.getBlockPos(), range, Blocks.EMERALD_ORE, Blocks.DEEPSLATE_EMERALD_ORE));
        if (getToggle("gold")) found.addAll(WorldScanner.getInstance().findBlocksCached(player.getBlockPos(), range, Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE));
        long now = System.currentTimeMillis();
        for (BlockPos pos : found) {
            long key = pos.asLong();
            if (alertedVeins.containsKey(key) && now - alertedVeins.get(key) < 60000) continue;
            alertedVeins.put(key, now);
            // Sound + toast + coords
            player.playSound(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.5f);
            String block = client.world.getBlockState(pos).getBlock().toString();
            String msg = "§b[Ore] " + block + " at " + pos.getX() + "," + pos.getY() + "," + pos.getZ() + " (est. 7 blocks)";
            player.sendMessage(net.minecraft.text.Text.of(msg), false);
            com.voidclient.notification.NotificationManager.getInstance().info("Ore Found: " + block + " nearby!");
            VoidClientMod.LOGGER.info(msg);
        }
        alertedVeins.entrySet().removeIf(e -> now - e.getValue() > 60000);
    }
}
