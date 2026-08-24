package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Blocks;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

public class AutoCrystalModule extends Module {
    private int placeCooldown = 0;
    private int breakCooldown = 0;

    public AutoCrystalModule() {
        super("Auto Crystal", "Place obsidian->crystal->explode chain with damage calc", ModuleCategory.COMBAT);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("placeRange", "Place Range", "Max place distance", 3, 6, 5));
        addSetting(ModuleSetting.number("breakRange", "Break Range", "Max break distance", 3, 6, 5));
        addSetting(ModuleSetting.number("minDamage", "Min Damage", "Min target damage to place", 4, 12, 6));
        addSetting(ModuleSetting.toggle("antiSuicide", "Anti Suicide", "Only if targetDamage > self*1.5", true));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Auto Crystal enabled"); }

    @Override
    public void onDisable() {}

    @Override
    public void onTick() {
        if (player == null || client.world == null) return;
        if (placeCooldown > 0) placeCooldown--;
        if (breakCooldown > 0) breakCooldown--;
        var target = findTarget();
        if (target == null) return;
        // Break existing crystals first
        if (breakCooldown == 0) {
            var crystal = findBestCrystal(target);
            if (crystal != null) {
                double selfDmg = calculateDamage(crystal.getPos(), player.getPos());
                double targetDmg = calculateDamage(crystal.getPos(), target.getPos());
                if (!getToggle("antiSuicide") || targetDmg > selfDmg * 1.5) {
                    PlayerController.getInstance().attackEntity(crystal);
                    breakCooldown = 4;
                    return;
                }
            }
        }
        // Place new
        if (placeCooldown == 0) {
            BlockPos best = findBestPlace(target);
            if (best != null) {
                double selfDmg = calculateDamage(Vec3d.ofCenter(best).add(0,1,0), player.getPos());
                double targetDmg = calculateDamage(Vec3d.ofCenter(best).add(0,1,0), target.getPos());
                if (targetDmg >= getNumber("minDamage") && (!getToggle("antiSuicide") || targetDmg > selfDmg * 1.5)) {
                    // Place obsidian if needed
                    BlockPos base = best;
                    if (client.world.getBlockState(base).isAir()) {
                        if (hasBlock(Blocks.OBSIDIAN) && PlayerController.getInstance().placeBlock(base, Direction.UP)) {
                            // Wait next tick for crystal
                            placeCooldown = 2;
                            return;
                        }
                    } else if (client.world.getBlockState(base).isOf(Blocks.OBSIDIAN) || client.world.getBlockState(base).isOf(Blocks.BEDROCK)) {
                        // Place crystal
                        if (hasCrystal() && PlayerController.getInstance().placeBlock(base.up(), Direction.UP)) {
                            placeCooldown = 4;
                        }
                    }
                }
            }
        }
    }

    private net.minecraft.entity.LivingEntity findTarget() {
        int range = getNumber("placeRange");
        var list = client.world.getEntitiesByClass(net.minecraft.entity.LivingEntity.class, player.getBoundingBox().expand(range), e -> e != player && e.isAlive());
        net.minecraft.entity.LivingEntity best = null;
        double closest = Double.MAX_VALUE;
        for (var e : list) { double d=player.squaredDistanceTo(e); if(d<closest){closest=d; best=e;} }
        return best;
    }

    private EndCrystalEntity findBestCrystal(net.minecraft.entity.LivingEntity target) {
        int range = getNumber("breakRange");
        var list = client.world.getEntitiesByClass(EndCrystalEntity.class, player.getBoundingBox().expand(range), e -> e.isAlive());
        EndCrystalEntity best=null; double bestDmg=0;
        for (var c: list) {
            double d=calculateDamage(c.getPos(), target.getPos());
            if(d>bestDmg){bestDmg=d; best=c;}
        }
        return best;
    }

    private BlockPos findBestPlace(net.minecraft.entity.LivingEntity target) {
        BlockPos best=null; double bestScore=-1;
        BlockPos tPos = target.getBlockPos();
        for (int x=-2;x<=2;x++) for (int z=-2;z<=2;z++) {
            BlockPos p = tPos.add(x,0,z);
            if (!isValidPlace(p)) continue;
            double targetDmg = calculateDamage(Vec3d.ofCenter(p).add(0,1,0), target.getPos());
            double selfDmg = calculateDamage(Vec3d.ofCenter(p).add(0,1,0), player.getPos());
            double score = targetDmg - selfDmg*0.5;
            if (score>bestScore){bestScore=score; best=p;}
        }
        return best;
    }

    private boolean isValidPlace(BlockPos pos) {
        var base = client.world.getBlockState(pos);
        if (!base.isOf(Blocks.OBSIDIAN) && !base.isOf(Blocks.BEDROCK) && !base.isAir()) return false;
        var above = client.world.getBlockState(pos.up());
        if (!above.isAir()) return false;
        var above2 = client.world.getBlockState(pos.up().up());
        if (!above2.isAir()) return false;
        return true;
    }

    private double calculateDamage(Vec3d crystal, Vec3d target) {
        double dist = crystal.distanceTo(target);
        if (dist > 12) return 0;
        double exposure = 1 - dist/12;
        // Simplified: base 12 damage * exposure, with blast resistance
        return 12 * exposure * exposure;
    }

    private boolean hasBlock(net.minecraft.block.Block b) {
        for(int i=0;i<player.getInventory().size();i++) if(player.getInventory().getStack(i).isOf(b.asItem())) return true;
        return false;
    }
    private boolean hasCrystal() {
        for(int i=0;i<player.getInventory().size();i++) if(player.getInventory().getStack(i).isOf(net.minecraft.item.Items.END_CRYSTAL)) return true;
        return false;
    }
}
