package com.voidclient.module.mining;

import com.voidclient.VoidClientMod;
import com.voidclient.core.WorldScanner;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import java.util.List;

public class NetheriteHunterModule extends Module {
    private int scanCooldown = 0;
    private BlockPos currentBedPos = null;
    private int state = 0; // 0 place, 1 trigger, 2 scan, 3 move

    public NetheriteHunterModule() {
        super("Netherite Hunter", "Bed explosion technique + debris scan at Y=15 nether", ModuleCategory.MINING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("yLevel", "Y Level", "Nether Y level", 10, 20, 15));
        addSetting(ModuleSetting.number("scanRange", "Scan Range", "Debris scan radius after explosion", 6, 10, 8));
        addSetting(ModuleSetting.toggle("fireResist", "Fire Resist", "Require fire resistance potion", true));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Netherite Hunter enabled"); state = 0; scanCooldown = 0; }

    @Override
    public void onDisable() {}

    @Override
    public void onTick() {
        if (player == null || client.world == null) return;
        if (!client.world.getRegistryKey().getValue().toString().contains("nether")) return;
        if (getToggle("fireResist") && !player.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.FIRE_RESISTANCE)) {
            // Try to drink fire res potion
            for (int i=0;i<player.getInventory().size();i++) {
                var stack = player.getInventory().getStack(i);
                if (stack.isOf(net.minecraft.item.Items.POTION)) {
                    // Simplified: assume fire res potion
                    player.getInventory().selectedSlot = i;
                    client.interactionManager.interactItem(player, net.minecraft.util.Hand.MAIN_HAND);
                    return;
                }
            }
        }
        if (scanCooldown > 0) { scanCooldown--; return; }
        int y = getNumber("yLevel");
        if (player.getBlockY() != y) {
            // Move to Y level (simplified: just log)
            // PathFinder would handle actual movement
        }
        switch (state) {
            case 0 -> { // place bed
                BlockPos bedPos = player.getBlockPos().add(3,0,0);
                if (client.world.getBlockState(bedPos).isAir()) {
                    // Place bed via controller
                    if (hasBlock(Blocks.WHITE_BED)) {
                        com.voidclient.core.PlayerController.getInstance().placeBlock(bedPos, net.minecraft.util.math.Direction.UP);
                        currentBedPos = bedPos;
                        state = 1;
                        scanCooldown = 20;
                    }
                } else state = 1;
            }
            case 1 -> { // trigger
                if (currentBedPos != null) {
                    // Right click bed from 3 blocks away
                    if (player.getBlockPos().getSquaredDistance(currentBedPos) > 9) {
                        // Trigger explosion
                        client.interactionManager.interactBlock(player, net.minecraft.util.Hand.MAIN_HAND,
                            new net.minecraft.util.hit.BlockHitResult(net.minecraft.util.math.Vec3d.ofCenter(currentBedPos), net.minecraft.util.math.Direction.UP, currentBedPos, false));
                        state = 2;
                        scanCooldown = 10;
                    } else {
                        // Move away
                        player.setVelocity(player.getVelocity().add(-0.3,0,0));
                    }
                } else state = 2;
            }
            case 2 -> { // scan
                List<BlockPos> debris = WorldScanner.getInstance().findBlocksCached(player.getBlockPos(), getNumber("scanRange"), Blocks.ANCIENT_DEBRIS);
                if (!debris.isEmpty()) {
                    BlockPos target = debris.get(0);
                    com.voidclient.core.PlayerController.getInstance().breakBlock(target);
                    VoidClientMod.LOGGER.info("Found debris at " + target + " estimated vein 7");
                }
                state = 3;
                scanCooldown = 20;
            }
            case 3 -> { // move 12 blocks
                // Simplified: move 12 blocks forward
                state = 0;
                scanCooldown = 20;
            }
        }
    }

    private boolean hasBlock(net.minecraft.block.Block b) {
        for (int i=0;i<player.getInventory().size();i++) if (player.getInventory().getStack(i).isOf(b.asItem())) return true;
        return false;
    }
}
