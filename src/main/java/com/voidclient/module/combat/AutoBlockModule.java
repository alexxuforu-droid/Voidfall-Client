package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;

public class AutoBlockModule extends Module {

    private int blockCooldown = 0;
    private boolean wasBlocking = false;

    public AutoBlockModule() {
        super("Auto Block", "Automatically block with shield when attacked", ModuleCategory.COMBAT);
    }

    @Override
    protected void registerSettings() {
        // 7.0.0 P0.1: the internal "enabled" toggle is DELETED — the UI
        // toggle is the one true toggle (duplicate switch removed).
        addSetting(ModuleSetting.number("health", "Health Threshold", "Block when health below %", 1, 100, 40));
        addSetting(ModuleSetting.toggle("predict", "Predict", "Predict incoming attacks", true));
        addSetting(ModuleSetting.number("delay", "Delay", "Ticks before unblocking", 1, 20, 3));
        addSetting(ModuleSetting.toggle("onlySword", "Only With Sword", "Only block when holding sword", false));
        addSetting(ModuleSetting.toggle("silent", "Silent", "Don't show block animation", false));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Auto Block enabled");
    }

    @Override
    public void onDisable() {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player != null && player.isUsingItem()) {
            player.stopUsingItem();
        }
    }

    @Override
    public void onTick() {
        if (player == null || client.world == null) return;

        if (blockCooldown > 0) {
            blockCooldown--;
            return;
        }

        // 5.1.0: the trigger threshold scales with power — P1 uses the
        // setting (50%); each power level above 1 blocks 10% earlier, P5
        // blocks at setting+40 (paranoid shield up almost always in fights).
        double settingPct = getNumber("health");
        double boostPct = (powerScaleF(1.0f, 0.5f) - 1.0f) * 10.0; // 0..40
        double threshold = Math.min(100.0, settingPct + boostPct);

        double healthPct = player.getHealth() / player.getMaxHealth() * 100;
        if (healthPct > threshold) {
            if (wasBlocking) {
                player.stopUsingItem();
                wasBlocking = false;
            }
            return;
        }

        // Predict incoming attacks
        if (getToggle("predict")) {
            boolean shouldBlock = false;
            
            // Check for nearby hostile mobs/players attacking
            var list = client.world.getEntitiesByClass(net.minecraft.entity.LivingEntity.class,
                player.getBoundingBox().expand(6), e -> e != player && e.isAlive() && 
                    (e instanceof net.minecraft.entity.mob.Monster || e instanceof net.minecraft.entity.player.PlayerEntity));
            
            for (var e : list) {
                if (e.squaredDistanceTo(player) < 36) { // 6 blocks
                    // Check if entity is looking at player
                    net.minecraft.util.math.Vec3d look = e.getRotationVec(1f);
                    net.minecraft.util.math.Vec3d toPlayer = player.getPos().subtract(e.getEyePos()).normalize();
                    double angle = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, look.dotProduct(toPlayer)))));
                    if (angle < 30) { // Entity looking at player
                        shouldBlock = true;
                        break;
                    }
                }
            }
            
            // Also block when low health and taking damage recently
            if (player.hurtTime > 0) {
                shouldBlock = true;
            }
            
            if (shouldBlock) {
                ItemStack offhand = player.getOffHandStack();
                if (offhand.getItem() == Items.SHIELD) {
                    if (!player.isUsingItem()) {
                        player.setCurrentHand(Hand.OFF_HAND);
                        wasBlocking = true;
                    }
                } else if (getToggle("onlySword")) {
                    ItemStack mainhand = player.getMainHandStack();
                    if (mainhand.getItem() == Items.NETHERITE_SWORD || mainhand.getItem() == Items.DIAMOND_SWORD ||
                        mainhand.getItem() == Items.IRON_SWORD || mainhand.getItem() == Items.STONE_SWORD ||
                        mainhand.getItem() == Items.WOODEN_SWORD) {
                        if (!player.isUsingItem()) {
                            player.setCurrentHand(Hand.MAIN_HAND);
                            wasBlocking = true;
                        }
                    }
                }
            } else if (wasBlocking) {
                if (blockCooldown > 0) {
                    blockCooldown--;
                } else {
                    player.stopUsingItem();
                    wasBlocking = false;
                }
            }
        } else if (wasBlocking) {
            if (blockCooldown > 0) {
                blockCooldown--;
            } else {
                player.stopUsingItem();
                wasBlocking = false;
            }
        }
    }

    public void setBlockCooldown(int ticks) {
        blockCooldown = ticks;
    }
}