package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleDependency;
import com.voidclient.module.ModuleSetting;
import net.minecraft.entity.mob.PiglinEntity;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;

import java.util.List;

/**
 * Piglin Barter - Throw gold ingots at piglins to barter for items.
 */
public class PiglinBarterModule extends Module {

    private InventoryManager inventory;
    private int bartersCompleted = 0;
    private int barterCooldown = 0;
    private int goldThrown = 0;

    public PiglinBarterModule() {
        super("Piglin Barter", "Auto-barter with piglins using gold ingots", ModuleCategory.COMBAT);
        inventory = InventoryManager.getInstance();
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("barterRange", "Barter Range", "Max distance to piglins", 2, 10, 5));
        addSetting(ModuleSetting.number("maxGold", "Max Gold Per Session", "Stop after throwing this many gold", 1, 64, 32));
    }

    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.item(Items.GOLD_INGOT, "Requires Gold Ingots in inventory"));
        addDependency(ModuleDependency.dimension("the_nether", "Requires Nether dimension"));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Piglin Barter enabled");
        bartersCompleted = 0;
        goldThrown = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Piglin Barter disabled. Barters: " + bartersCompleted + ", Gold used: " + goldThrown);
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (barterCooldown > 0) { barterCooldown--; return; }

        if (goldThrown >= getNumber("maxGold")) {
            VoidClientMod.LOGGER.info("Max gold limit reached");
            disable();
            return;
        }

        // Find nearby piglins
        List<PiglinEntity> piglins = player.getWorld().getEntitiesByClass(
            PiglinEntity.class,
            player.getBoundingBox().expand(getNumber("barterRange")),
            p -> p.isAlive() && !p.isBaby()
        );

        if (piglins.isEmpty()) return;

        // Ensure gold is in hand
        if (player.getMainHandStack().getItem() != Items.GOLD_INGOT) {
            if (!inventory.swapToItem(Items.GOLD_INGOT)) return;
        }

        // Throw gold at nearest piglin
        PiglinEntity target = piglins.get(0);
        player.setYaw((float) Math.toDegrees(Math.atan2(
            -(target.getX() - player.getX()), target.getZ() - player.getZ()
        )));

        // Drop gold item for piglin
        var client = net.minecraft.client.MinecraftClient.getInstance();
        if (client.interactionManager != null) {
            client.interactionManager.interactEntity(player, target, Hand.MAIN_HAND);
        }

        bartersCompleted++;
        goldThrown++;
        barterCooldown = 40; // 2 seconds between barters
    }
}
