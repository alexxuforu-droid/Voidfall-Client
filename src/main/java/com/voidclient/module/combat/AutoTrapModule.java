package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

public class AutoTrapModule extends Module {
    private PlayerEntity target = null;
    private int placeCooldown = 0;

    public AutoTrapModule() {
        super("Auto Trap", "Place obsidian around target player", ModuleCategory.COMBAT);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("range", "Range", "Max distance to target", 3, 6, 4));
        addSetting(ModuleSetting.toggle("requireLOS", "Require LOS", "Need line of sight", true));
        addSetting(ModuleSetting.toggle("antiBreak", "Anti Break", "Cancel if target breaks faster", true));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Auto Trap enabled"); target = null; }

    @Override
    public void onDisable() { target = null; }

    @Override
    public void onTick() {
        if (player == null || client.world == null) return;
        if (placeCooldown > 0) placeCooldown--;
        target = findTarget();
        if (target == null) return;
        if (!hasObsidian()) return;
        if (getToggle("requireLOS") && !hasLOS(target)) return;
        // Check if already surrounded
        if (isSurrounded(target)) return;
        // Sequence: feet N/E/S/W -> head top, recalc if moves
        BlockPos base = target.getBlockPos();
        BlockPos[] order = new BlockPos[]{
            base.add(1,0,0), base.add(-1,0,0), base.add(0,0,1), base.add(0,0,-1), base.add(0,1,0)
        };
        for (BlockPos pos : order) {
            if (placeCooldown > 0) break;
            if (client.world.getBlockState(pos).isAir()) {
                // Anti-break: if target is mining this pos, skip
                if (getToggle("antiBreak") && target.getBlockPos().equals(pos)) {
                    // Check if target is swinging at this block
                    if (target.handSwinging) continue;
                }
                if (PlayerController.getInstance().placeBlock(pos, Direction.UP)) {
                    placeCooldown = 4;
                    break; // one per tick
                }
            }
        }
        // Recalc if target moved >1 block during placement — handled next tick via findTarget
    }

    private PlayerEntity findTarget() {
        int range = getNumber("range");
        var list = client.world.getEntitiesByClass(PlayerEntity.class, player.getBoundingBox().expand(range), e -> e != player && e.isAlive() && !e.isSpectator());
        PlayerEntity best = null;
        double closest = Double.MAX_VALUE;
        for (var p : list) {
            double d = player.squaredDistanceTo(p);
            if (d < closest) { closest = d; best = p; }
        }
        return best;
    }

    private boolean hasObsidian() {
        for (int i=0;i<player.getInventory().size();i++) if (player.getInventory().getStack(i).isOf(net.minecraft.item.Items.OBSIDIAN)) return true;
        return false;
    }

    private boolean hasLOS(PlayerEntity t) {
        Vec3d eyes = player.getEyePos();
        Vec3d target = t.getEyePos();
        var hit = client.world.raycast(new net.minecraft.world.RaycastContext(eyes, target, net.minecraft.world.RaycastContext.ShapeType.COLLIDER, net.minecraft.world.RaycastContext.FluidHandling.NONE, player));
        return hit.getType() == net.minecraft.util.hit.HitResult.Type.MISS || hit.getPos().distanceTo(target) < 1;
    }

    private boolean isSurrounded(PlayerEntity t) {
        BlockPos base = t.getBlockPos();
        BlockPos[] check = new BlockPos[]{ base.add(1,0,0), base.add(-1,0,0), base.add(0,0,1), base.add(0,0,-1) };
        int surrounded = 0;
        for (BlockPos p : check) if (!client.world.getBlockState(p).isAir()) surrounded++;
        return surrounded >= 4;
    }
}
