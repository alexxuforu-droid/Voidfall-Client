package com.voidclient.module.travel;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.util.math.BlockPos;

public class NetherHubModule extends Module {
    public NetherHubModule() {
        super("Nether Hub", "Coordinate conversion (overworld÷8=nether), navigate to portal, travel nether highway", ModuleCategory.TRAVEL);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("targetX", "Target X", "Overworld target X", -10000, 10000, 1000));
        addSetting(ModuleSetting.number("targetZ", "Target Z", "Overworld target Z", -10000, 10000, 1000));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Nether Hub enabled"); }

    @Override
    public void onDisable() {}

    @Override
    public void onTick() {
        if (player == null || client.world == null) return;
        boolean isNether = client.world.getRegistryKey().getValue().toString().contains("nether");
        int tx = getNumber("targetX"), tz = getNumber("targetZ");
        // Convert
        int netherX = tx / 8, netherZ = tz / 8;
        BlockPos target = isNether ? new BlockPos(netherX, player.getBlockY(), netherZ) : new BlockPos(tx, player.getBlockY(), tz);
        // Find nearest portal
        var portals = com.voidclient.core.WorldScanner.getInstance().findBlocksCached(player.getBlockPos(), 32, net.minecraft.block.Blocks.NETHER_PORTAL);
        if (portals.isEmpty()) {
            player.sendMessage(net.minecraft.text.Text.of("§cNo portal within 32"), true);
            return;
        }
        BlockPos portal = portals.get(0);
        // Path to portal via PlayerController
        if (!player.getBlockPos().isWithinDistance(portal, 2)) {
            net.minecraft.util.math.Vec3d dir = net.minecraft.util.math.Vec3d.ofCenter(portal).subtract(player.getPos()).normalize().multiply(0.3);
            player.setVelocity(dir.x, player.getVelocity().y, dir.z);
        } else {
            // Enter portal
            player.setVelocity(0,0,0);
            VoidClientMod.LOGGER.info("Reached portal to hub, target " + target);
        }
    }
}
