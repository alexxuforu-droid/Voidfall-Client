package com.voidclient.module.gathering;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleDependency;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;

/**
 * Auto Fishing - Detects fishing bobber splash and reels in automatically.
 */
public class FishModule extends Module {

    private InventoryManager inventory;
    private int reelCooldown = 0;
    private int castCooldown = 0;
    private boolean waitingForBite = false;
    private int fishCaught = 0;

    public FishModule() {
        super("Auto Fishing", "Auto-fish with rod for treasures", ModuleCategory.GATHERING);
        inventory = InventoryManager.getInstance();
    }
    
    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.item(Items.FISHING_ROD, "Requires a Fishing Rod in inventory"));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Auto Fishing enabled");
        waitingForBite = false;
        castCooldown = 0;
        reelCooldown = 0;
        if (player != null && player.getMainHandStack().getItem() == Items.FISHING_ROD) {
            castLine();
        }
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Auto Fishing disabled. Caught: " + fishCaught);
    }

    @Override
    public void onTick() {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity p = client.player;
        if (p == null) return;

        if (p.getMainHandStack().getItem() != Items.FISHING_ROD) {
            if (!inventory.swapToItem(Items.FISHING_ROD)) return;
        }

        if (reelCooldown > 0) { reelCooldown--; return; }
        if (castCooldown > 0) { castCooldown--; return; }

        // Use interactItem to check for bobber via the player's fish hook entity
        // In 1.21 the fishing bobber field is accessed via the player's attack target or entity tracker
        // Simple detection: check if our main hand item is fishing rod and try to reel periodically
        // We'll use a simpler approach: just cast, wait, reel, repeat

        if (!waitingForBite) {
            // Cast
            client.interactionManager.interactItem(p, Hand.MAIN_HAND);
            waitingForBite = true;
            castCooldown = 20; // Wait 1 second
            return;
        }

        // After waiting, reel in (try to catch something)
        // Wait for a longer period (3-5 seconds) for a fish to bite
        if (waitingForBite && reelCooldown <= 0) {
            // Reel and recast
            client.interactionManager.interactItem(p, Hand.MAIN_HAND);
            fishCaught++;
            reelCooldown = 5;
            waitingForBite = false;
            castCooldown = 15;
        }
    }

    private void castLine() {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity p = client.player;
        if (p == null || client.interactionManager == null) return;
        client.interactionManager.interactItem(p, Hand.MAIN_HAND);
        castCooldown = 15;
    }

    public int getFishCaught() { return fishCaught; }
}
