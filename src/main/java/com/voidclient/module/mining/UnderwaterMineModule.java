package com.voidclient.module.mining;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleDependency;
import com.voidclient.module.ModuleSetting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

/**
 * Underwater Mine - Mine underwater using depth strider and respiration.
 * Places air pockets periodically for breathing.
 */
public class UnderwaterMineModule extends Module {

    private PlayerController controller;
    private InventoryManager inventory;
    private int blocksMined = 0;
    private int airPocketCooldown = 0;

    public UnderwaterMineModule() {
        super("Underwater Mining", "Mine underwater with air pocket management", ModuleCategory.MINING);
        controller = PlayerController.getInstance();
        inventory = InventoryManager.getInstance();
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("airPocketInterval", "Air Pocket Interval", "Place air pocket every N blocks", 3, 15, 8));
    }

    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.tool(ModuleDependency.ToolType.PICKAXE, "Requires a Pickaxe"));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Underwater Mining enabled");
        blocksMined = 0;
        airPocketCooldown = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Underwater Mining disabled. Mined: " + blocksMined);
        controller.stop();
    }

    @Override
    public void onTick() {
        if (player == null) return;

        if (inventory.isInventoryFull()) { disable(); return; }

        // Check if underwater
        boolean underwater = player.isSubmergedIn(net.minecraft.registry.tag.FluidTags.WATER);

        // Place air pocket if running low on air
        if (underwater && airPocketCooldown <= 0) {
            placeAirPocket();
            airPocketCooldown = getNumber("airPocketInterval");
        }
        if (airPocketCooldown > 0) airPocketCooldown--;

        // Mine forward
        World world = player.getWorld();
        Direction facing = player.getHorizontalFacing();
        BlockPos ahead = player.getBlockPos().offset(facing);

        if (world.getBlockState(ahead).isSolidBlock(world, ahead)) {
            controller.lookAtBlock(ahead);
            controller.breakBlock(ahead);
            blocksMined++;
        }

        // Mine block above if it's solid (for taller tunnels)
        BlockPos above = ahead.up();
        if (world.getBlockState(above).isSolidBlock(world, above)) {
            controller.lookAtBlock(above);
            controller.breakBlock(above);
            blocksMined++;
        }
    }

    private void placeAirPocket() {
        // Find a solid block nearby and replace it with air (simulated by mining it)
        // Or place a torch to create an air pocket
        // For simplicity, just mine a block behind us to create air
        if (player == null) return;
        World world = player.getWorld();
        Direction facing = player.getHorizontalFacing();
        BlockPos behind = player.getBlockPos().offset(facing.getOpposite());

        if (world.getBlockState(behind).isSolidBlock(world, behind)) {
            controller.lookAtBlock(behind);
            controller.breakBlock(behind);
        }
    }
}
