package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.core.MixinAccessor;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;

public class CriticalHitsModule extends Module {

    private int critCooldown = 0;
    private boolean wasOnGround = true;

    public CriticalHitsModule() {
        super("Critical Hits", "Force 150% damage critical hits every attack via ground spoof + fall distance", ModuleCategory.COMBAT);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("always", "Always Crit", "Force crit on every attack", true));
        addSetting(ModuleSetting.toggle("groundSpoof", "Ground Spoof", "Spoof onGround packet for crit detection", true));
        addSetting(ModuleSetting.toggle("fallDistance", "Fall Distance", "Manipulate fall distance for crit", true));
        addSetting(ModuleSetting.toggle("packet", "Packet Crit", "Send attack packets with crit flag", true));
        addSetting(ModuleSetting.number("minFall", "Min Fall", "Minimum fall distance for crit (blocks)", 0, 5, 0));
        addSetting(ModuleSetting.toggle("onlyWeapons", "Only Weapons", "Only crit with swords/axes", true));
        addSetting(ModuleSetting.toggle("swing", "Swing Animation", "Show swing animation", true));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Critical Hits enabled");
        critCooldown = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Critical Hits disabled");
    }

    @Override
    public void onTick() {
        if (player == null) return;

        // Force crit conditions every tick
        if (getToggle("always")) {
            forceCritConditions();
        }

        if (critCooldown > 0) critCooldown--;
    }

    private void forceCritConditions() {
        net.minecraft.client.network.ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) return;

        // Ground spoof: send onGround=false when attacking, onGround=true when landing
        if (getToggle("groundSpoof")) {
            // This is handled by the mixin intercepting PlayerMoveC2SPacket
        }

        // Fall distance manipulation (field is on LivingEntity, not ClientPlayerEntity)
        if (getToggle("fallDistance")) {
            // Ensure fall distance is enough for crit (>0.003)
            if (player.fallDistance < 0.1f) {
                try {
                    var field = net.minecraft.entity.LivingEntity.class.getDeclaredField("fallDistance");
                    field.setAccessible(true);
                    field.setFloat(player, 0.5f);
                } catch (Exception ignored) {}
            }
        }

        // Only weapons check
        if (getToggle("onlyWeapons")) {
            var stack = player.getMainHandStack();
            if (!stack.isEmpty()) {
                String name = stack.getItem().toString().toLowerCase();
                if (!name.contains("sword") && !name.contains("axe") && !name.contains("trident")) {
                    return;
                }
            }
        }
    }

    /** Called from mixin when attacking entity */
    public boolean shouldCrit(LivingEntity target) {
        if (!getToggle("always")) return false;
        if (critCooldown > 0) return false;

        if (getToggle("groundSpoof")) {
            // Server checks: onGround=false + fallDistance > 0.003
            // We spoof this via packet manipulation
            return true;
        }
        return false;
    }

    public void onAttack() {
        critCooldown = 1; // 1 tick cooldown
    }

    public float getMinFall() {
        return getNumber("minFall");
    }
}