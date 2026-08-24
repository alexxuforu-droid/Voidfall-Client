package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public class ScaffoldPvPModule extends Module {
    private final PlayerController controller = PlayerController.getInstance();
    private String state = "IDLE";
    private int placeCooldown = 0;
    private int trapCooldown = 0;

    public ScaffoldPvPModule() {
        super("Scaffold PvP", "Auto-place blocks under feet while bridging/fighting, trap targets", ModuleCategory.COMBAT);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("scaffold", "Scaffold", "Place blocks under feet when bridging", true));
        addSetting(ModuleSetting.toggle("trap", "Auto Trap", "Place 4+1 obsidian around target's feet+head", true));
        addSetting(ModuleSetting.number("placeDelay", "Place Delay", "Ticks between placements", 1, 10, 3));
        addSetting(ModuleSetting.dropdown("blockPriority", "Block Priority", "Block selection order", new String[]{"Obsidian> Cobble> Dirt", "Cobble> Dirt", "Any"}, 0));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Scaffold PvP enabled");
        state = "IDLE";
        placeCooldown = 0;
        trapCooldown = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Scaffold PvP disabled");
    }

    @Override
    public void onTick() {
        if (player == null || client.world == null) return;
        if (placeCooldown > 0) placeCooldown--;
        if (trapCooldown > 0) trapCooldown--;

        // State machine: IDLE -> BRIDGING -> FIGHTING -> TRAPPING
        boolean bridging = player.getVelocity().lengthSquared() > 0.01 && player.isOnGround() && client.world.getBlockState(player.getBlockPos().down()).isAir();
        boolean fighting = client.world.getEntitiesByClass(net.minecraft.entity.player.PlayerEntity.class, player.getBoundingBox().expand(6), e -> e != player && e.isAlive()).size() > 0;

        if (bridging && getToggle("scaffold")) state = "BRIDGING";
        else if (fighting) {
            // Check if we should trap
            var target = findClosestTarget(4);
            if (target != null && getToggle("trap") && trapCooldown == 0 && hasObsidian()) {
                state = "TRAPPING";
                trapTarget(target);
                trapCooldown = 20;
            } else {
                state = "FIGHTING";
                if (bridging) doScaffold();
            }
        } else {
            state = "IDLE";
            if (bridging && getToggle("scaffold")) doScaffold();
        }

        if ("BRIDGING".equals(state) && placeCooldown == 0) {
            doScaffold();
        }
    }

    private void doScaffold() {
        if (placeCooldown > 0) return;
        BlockPos under = player.getBlockPos().down();
        if (!client.world.getBlockState(under).isAir()) return;
        // Block selection: obsidian > cobblestone > dirt
        String priority = getDropdown("blockPriority");
        net.minecraft.block.Block toPlace = null;
        if (priority.contains("Obsidian") && hasBlock(Blocks.OBSIDIAN)) toPlace = Blocks.OBSIDIAN;
        else if (hasBlock(Blocks.COBBLESTONE)) toPlace = Blocks.COBBLESTONE;
        else if (hasBlock(Blocks.DIRT)) toPlace = Blocks.DIRT;
        else if (hasBlock(Blocks.NETHERRACK)) toPlace = Blocks.NETHERRACK;
        if (toPlace == null) return;
        // Place via controller on adjacent face
        if (controller.placeBlock(under, Direction.UP)) {
            placeCooldown = getNumber("placeDelay");
        }
    }

    private void trapTarget(net.minecraft.entity.player.PlayerEntity target) {
        BlockPos base = target.getBlockPos();
        BlockPos[] trapPos = new BlockPos[]{
            base.add(1,0,0), base.add(-1,0,0), base.add(0,0,1), base.add(0,0,-1),
            base.add(0,1,0)
        };
        int placed = 0;
        for (BlockPos pos : trapPos) {
            if (placed >= 3) break; // max 3 per tick to respect packet limit
            if (client.world.getBlockState(pos).isAir()) {
                if (controller.placeBlock(pos, Direction.UP)) placed++;
            }
        }
    }

    private net.minecraft.entity.player.PlayerEntity findClosestTarget(double range) {
        var list = client.world.getEntitiesByClass(net.minecraft.entity.player.PlayerEntity.class, player.getBoundingBox().expand(range), e -> e != player && e.isAlive() && !e.isSpectator());
        net.minecraft.entity.player.PlayerEntity closest = null;
        double best = Double.MAX_VALUE;
        for (var e : list) {
            double d = player.squaredDistanceTo(e);
            if (d < best) { best = d; closest = e; }
        }
        return closest;
    }

    private boolean hasObsidian() {
        for (int i=0;i<player.getInventory().size();i++) if (player.getInventory().getStack(i).isOf(net.minecraft.item.Items.OBSIDIAN)) return true;
        return false;
    }

    private boolean hasBlock(net.minecraft.block.Block block) {
        for (int i=0;i<player.getInventory().size();i++) if (player.getInventory().getStack(i).isOf(block.asItem())) return true;
        return false;
    }
}
