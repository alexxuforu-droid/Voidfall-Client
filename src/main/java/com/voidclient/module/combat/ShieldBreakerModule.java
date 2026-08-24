package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;

public class ShieldBreakerModule extends Module {
    private int cooldown = 0;

    public ShieldBreakerModule() {
        super("Shield Breaker", "Detect blocking, switch to axe, sprint-hit to disable shield 5s", ModuleCategory.COMBAT);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("range", "Range", "Attack range", 3, 6, 3));
        addSetting(ModuleSetting.toggle("autoSwitch", "Auto Switch", "Switch to axe then back to sword", true));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Shield Breaker enabled"); }

    @Override
    public void onDisable() {}

    @Override
    public void onTick() {
        if (player == null || client.world == null) return;
        if (cooldown > 0) cooldown--;
        var target = findTarget();
        if (target == null) return;
        if (!(target instanceof PlayerEntity pe)) return;
        boolean blocking = pe.isBlocking();
        if (!blocking) return;
        if (player.distanceTo(target) > getNumber("range")) return;
        if (player.getAttackCooldownProgress(0f) < 1f) return;
        // Switch to axe
        int axeSlot = findItem(Items.DIAMOND_AXE, Items.IRON_AXE, Items.NETHERITE_AXE);
        if (axeSlot == -1 && getToggle("autoSwitch")) return;
        int prev = player.getInventory().selectedSlot;
        if (axeSlot != -1 && getToggle("autoSwitch")) player.getInventory().selectedSlot = axeSlot;
        // Sprint-hit
        player.setSprinting(true);
        PlayerController.getInstance().attackEntity(target);
        cooldown = 10;
        // Switch back to sword next tick
        if (getToggle("autoSwitch")) {
            int swordSlot = findItem(Items.DIAMOND_SWORD, Items.IRON_SWORD, Items.NETHERITE_SWORD);
            if (swordSlot != -1) {
                // Delay switch back by 1 tick to allow attack
                new Thread(() -> {
                    try { Thread.sleep(50); } catch (Exception ignored) {}
                    if (player != null) player.getInventory().selectedSlot = swordSlot;
                }).start();
            } else {
                player.getInventory().selectedSlot = prev;
            }
        }
    }

    private LivingEntity findTarget() {
        var list = client.world.getEntitiesByClass(LivingEntity.class, player.getBoundingBox().expand(getNumber("range")), e -> e != player && e.isAlive());
        LivingEntity best=null; double c=Double.MAX_VALUE;
        for(var e:list){double d=player.squaredDistanceTo(e); if(d<c){c=d; best=e;}}
        return best;
    }

    private int findItem(net.minecraft.item.Item... items) {
        for (int i=0;i<9;i++) {
            var stack = player.getInventory().getStack(i);
            for (var it : items) if (stack.isOf(it)) return i;
        }
        return -1;
    }
}
