package com.voidclient.module.farming;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.entity.mob.ZombifiedPiglinEntity;

public class GoldFarmModule extends Module {
    public GoldFarmModule() {
        super("Gold Farm", "Portal-based gold farm: aggro piglins through portal, kill on other side", ModuleCategory.FARMING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("portalRange", "Portal Range", "Portal detection range", 8, 32, 16));
        addSetting(ModuleSetting.toggle("autoAggro", "Auto Aggro", "Aggro piglins via portal", true));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Gold Farm enabled"); }

    @Override
    public void onDisable() {}

    @Override
    public void onTick() {
        if (player == null || client.world == null) return;
        // Find portal
        var portals = com.voidclient.core.WorldScanner.getInstance().findBlocksCached(player.getBlockPos(), getNumber("portalRange"), net.minecraft.block.Blocks.NETHER_PORTAL);
        if (portals.isEmpty()) return;
        var portal = portals.get(0);
        if (getToggle("autoAggro")) {
            // Find piglins near portal on nether side (if in overworld, piglins not there — need to be in nether)
            // Simplified: if in nether, hit piglin to aggro, then go through portal
            if (client.world.getRegistryKey().getValue().toString().contains("nether")) {
                var piglins = client.world.getEntitiesByClass(ZombifiedPiglinEntity.class, player.getBoundingBox().expand(8), e->e.isAlive() && !e.isAttacking());
                if (!piglins.isEmpty()) {
                    com.voidclient.core.PlayerController.getInstance().attackEntity(piglins.get(0));
                }
                // Go through portal
                if (player.getBlockPos().isWithinDistance(portal, 2)) {
                    // Step into portal
                    player.setVelocity(0,0,0);
                }
            } else {
                // Overworld side: kill piglins that came through
                var piglins = client.world.getEntitiesByClass(ZombifiedPiglinEntity.class, player.getBoundingBox().expand(8), e->e.isAlive());
                for (var pig : piglins) com.voidclient.core.PlayerController.getInstance().attackEntity(pig);
                // Collect gold
                var items = client.world.getEntitiesByClass(net.minecraft.entity.ItemEntity.class, player.getBoundingBox().expand(6), e->e.getStack().isOf(net.minecraft.item.Items.GOLD_NUGGET) || e.getStack().isOf(net.minecraft.item.Items.GOLD_INGOT));
                for (var item : items) {
                    var dir = item.getPos().subtract(player.getPos()).normalize().multiply(0.15);
                    player.setVelocity(dir.x, player.getVelocity().y, dir.z);
                    break;
                }
            }
        }
    }
}
