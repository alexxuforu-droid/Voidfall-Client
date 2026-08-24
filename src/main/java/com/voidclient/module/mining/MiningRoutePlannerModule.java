package com.voidclient.module.mining;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.util.math.BlockPos;

import java.util.*;

public class MiningRoutePlannerModule extends Module {
    private List<BlockPos> route = new ArrayList<>();
    private int routeIndex = 0;

    public MiningRoutePlannerModule() {
        super("Mining Route Planner", "Optimal branch pattern calculator for diamonds at Y=-59", ModuleCategory.MINING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("branchLength", "Branch Length", "Length each side", 12, 32, 24));
        addSetting(ModuleSetting.number("branchSpacing", "Spacing", "Blocks between branches", 2, 5, 3));
        addSetting(ModuleSetting.toggle("safetyStops", "Safety Stops", "Check inventory/durability every 8 branches", true));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Mining Route Planner enabled");
        generateRoute();
    }

    @Override
    public void onDisable() {}

    @Override
    public void onTick() {
        if (player == null || route.isEmpty()) return;
        // Provide route to PathFinder
        // Safety stops every 8 branches
        if (getToggle("safetyStops") && routeIndex % (8 * getNumber("branchLength") * 2) == 0 && routeIndex > 0) {
            // Check inventory 90%
            int full = 0;
            for (int i=0;i<player.getInventory().size();i++) if (!player.getInventory().getStack(i).isEmpty()) full++;
            if (full * 100 / player.getInventory().size() > 90) {
                player.sendMessage(net.minecraft.text.Text.of("§e[Route] Inventory 90% — returning to deposit"), true);
                return;
            }
            // Check tool durability <10%
            var stack = player.getMainHandStack();
            if (stack.isDamageable() && stack.getDamage() > stack.getMaxDamage() * 0.9) {
                player.sendMessage(net.minecraft.text.Text.of("§c[Route] Tool low durability — stopping"), true);
                return;
            }
        }
        // Return route for PathFinder
    }

    private void generateRoute() {
        route.clear();
        routeIndex = 0;
        if (player == null) return;
        BlockPos start = player.getBlockPos();
        int length = getNumber("branchLength");
        int spacing = getNumber("branchSpacing");
        int mainLength = 100;
        // Main tunnel
        for (int i=0;i<mainLength;i++) route.add(start.add(i,0,0));
        // Branches every 3 blocks, 24 each side
        for (int branch=0; branch<mainLength/spacing; branch++) {
            BlockPos branchStart = start.add(branch*spacing,0,0);
            for (int s=-length; s<=length; s++) {
                if (s==0) continue;
                route.add(branchStart.add(0,0,s));
            }
        }
        VoidClientMod.LOGGER.info("Generated mining route: " + route.size() + " positions, branches every " + spacing);
    }

    public List<BlockPos> getRoute() { return Collections.unmodifiableList(route); }
    public BlockPos getNextTarget() {
        if (routeIndex >= route.size()) return null;
        return route.get(routeIndex++);
    }
}
