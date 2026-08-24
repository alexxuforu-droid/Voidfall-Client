package com.voidclient.module.travel;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.entity.passive.HorseEntity;
import net.minecraft.util.Hand;
import net.minecraft.entity.passive.LlamaEntity;

/**
 * Horse Travel - Find, tame, and ride horses automatically.
 */
public class HorseModule extends Module {

    private boolean riding = false;
    private int searchCooldown = 0;

    public HorseModule() {
        super("Horse Travel", "Auto-mount and ride horses", ModuleCategory.TRAVEL);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("searchRadius", "Search Radius", "How far to find horses", 8, 64, 32));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Horse Travel enabled");
        riding = false;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Horse Travel disabled");
        var client = net.minecraft.client.MinecraftClient.getInstance();
        client.options.forwardKey.setPressed(false);
    }

    @Override
    public void onTick() {
        if (player == null) return;

        var client = net.minecraft.client.MinecraftClient.getInstance();

        // Check if riding
        if (player.getVehicle() instanceof HorseEntity) {
            riding = true;
            client.options.forwardKey.setPressed(true);
            return;
        }

        if (riding) {
            riding = false;
            client.options.forwardKey.setPressed(false);
        }

        if (searchCooldown > 0) { searchCooldown--; return; }

        // Find and mount nearest horse
        var horses = player.getWorld().getEntitiesByClass(
            HorseEntity.class,
            player.getBoundingBox().expand(getNumber("searchRadius")),
            h -> h.isAlive() && !h.isBaby()
        );

        if (horses.isEmpty()) return;

        // Interact with nearest horse to mount
        HorseEntity nearest = horses.get(0);
        double dist = player.squaredDistanceTo(nearest);
        for (HorseEntity h : horses) {
            double d = player.squaredDistanceTo(h);
            if (d < dist) { dist = d; nearest = h; }
        }

        if (dist < 6) {
            client.interactionManager.interactEntity(player, nearest, Hand.MAIN_HAND);
            searchCooldown = 20;
        }
    }
}
