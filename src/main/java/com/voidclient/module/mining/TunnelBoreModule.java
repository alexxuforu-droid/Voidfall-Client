package com.voidclient.module.mining;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public class TunnelBoreModule extends Module {
    private int progress = 0;

    public TunnelBoreModule() {
        super("Tunnel Bore", "3x3 tunnel boring machine: break 3x3 ahead, torches every 8, rails every 16", ModuleCategory.MINING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("length", "Length", "Tunnel length", 20, 200, 100));
        addSetting(ModuleSetting.toggle("torches", "Torches", "Place torches every 8", true));
        addSetting(ModuleSetting.toggle("rails", "Rails", "Place rails every 16", false));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Tunnel Bore enabled"); progress=0; }

    @Override
    public void onDisable() {}

    @Override
    public void onTick() {
        if (player == null || client.world == null) return;
        if (progress >= getNumber("length")) { disable(); return; }
        BlockPos front = player.getBlockPos().offset(player.getHorizontalFacing(), 1);
        // Break 3x3 ahead
        int broken = 0;
        for (int y=-1;y<=1;y++) for (int x=-1;x<=1;x++) for (int z=-1;z<=1;z++) {
            if (broken >= 3) break; // max 3 per tick
            Direction dir = player.getHorizontalFacing();
            BlockPos pos = front.add(
                dir == Direction.EAST || dir == Direction.WEST ? z : x,
                y,
                dir == Direction.NORTH || dir == Direction.SOUTH ? x : z
            );
            if (!client.world.getBlockState(pos).isAir() && client.world.getBlockState(pos).getBlock() != Blocks.BEDROCK) {
                PlayerController.getInstance().breakBlock(pos);
                broken++;
            }
        }
        if (broken == 0) {
            net.minecraft.util.math.Vec3d dir = new net.minecraft.util.math.Vec3d(player.getHorizontalFacing().getOffsetX(), 0, player.getHorizontalFacing().getOffsetZ());
            player.setVelocity(dir.multiply(0.2).add(player.getVelocity().x * 0.8, player.getVelocity().y, player.getVelocity().z * 0.8));
        }
        // Torches every 8
        if (getToggle("torches") && progress % 8 == 0) {
            BlockPos torchPos = front.add(0,1,0);
            if (client.world.getBlockState(torchPos).isAir() && hasBlock(Blocks.TORCH)) {
                PlayerController.getInstance().placeBlock(torchPos, Direction.DOWN);
            }
        }
        // Rails every 16
        if (getToggle("rails") && progress % 16 == 0) {
            BlockPos railPos = front.down();
            if (client.world.getBlockState(railPos.up()).isAir() && hasBlock(Blocks.RAIL)) {
                PlayerController.getInstance().placeBlock(railPos, Direction.UP);
            }
        }
        progress++;
    }

    private boolean hasBlock(net.minecraft.block.Block b) {
        for (int i=0;i<player.getInventory().size();i++) if (player.getInventory().getStack(i).isOf(b.asItem())) return true;
        return false;
    }
}
