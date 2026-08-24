package com.voidclient.module.utility;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleDependency;
import com.voidclient.module.ModuleSetting;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;

/**
 * Auto Pearl - Auto-throw ender pearl to escape when in danger.
 */
public class AutoPearlModule extends Module {

    private InventoryManager inventory;
    private int cooldown = 0;
    private int pearlsThrown = 0;

    public AutoPearlModule() {
        super("Auto Pearl", "Auto-throw ender pearl to escape danger", ModuleCategory.UTILITY);
        inventory = InventoryManager.getInstance();
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("dangerRange", "Danger Range", "Throw when mob is within this range", 2, 10, 4));
        addSetting(ModuleSetting.number("minHealth", "Min Health", "Only escape when health is below this", 1, 20, 8));
    }

    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.item(Items.ENDER_PEARL, "Requires Ender Pearls"));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Auto Pearl enabled");
        cooldown = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Auto Pearl disabled. Thrown: " + pearlsThrown);
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (cooldown > 0) { cooldown--; return; }

        if (player.getHealth() > getNumber("minHealth")) return;

        var mobs = player.getWorld().getEntitiesByClass(
            MobEntity.class,
            player.getBoundingBox().expand(getNumber("dangerRange")),
            mob -> !mob.isRemoved() && mob instanceof Monster && mob.canSee(player)
        );

        if (mobs.isEmpty()) return;

        if (!inventory.swapToItem(Items.ENDER_PEARL)) return;

        var client = net.minecraft.client.MinecraftClient.getInstance();
        if (client.interactionManager != null) {
            client.interactionManager.interactItem(player, Hand.MAIN_HAND);
        }
        pearlsThrown++;
        cooldown = 60;
    }
}
