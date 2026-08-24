package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.item.Items;

public class BowSpamModule extends Module {
    private int chargeTicks = 0;

    public BowSpamModule() {
        super("Bow Spam", "Rapid low-charge bow shots (3 ticks) for suppression", ModuleCategory.COMBAT);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("charge", "Charge Ticks", "Ticks to charge before release", 3, 10, 3));
        addSetting(ModuleSetting.number("cps", "CPS", "Shots per second target", 2, 6, 4));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Bow Spam enabled"); chargeTicks = 0; }

    @Override
    public void onDisable() {}

    @Override
    public void onTick() {
        if (player == null) return;
        var stack = player.getMainHandStack();
        if (!stack.isOf(Items.BOW)) return;
        if (player.isUsingItem()) {
            chargeTicks++;
            if (chargeTicks >= getNumber("charge")) {
                client.interactionManager.stopUsingItem(player);
                chargeTicks = 0;
            }
        } else {
            // Start drawing if target exists
            var target = findTarget();
            if (target != null) {
                client.interactionManager.interactItem(player, net.minecraft.util.Hand.MAIN_HAND);
                chargeTicks = 0;
            }
        }
    }

    private net.minecraft.entity.LivingEntity findTarget() {
        if (client.world == null) return null;
        var list = client.world.getEntitiesByClass(net.minecraft.entity.LivingEntity.class, player.getBoundingBox().expand(20), e -> e != player && e.isAlive());
        net.minecraft.entity.LivingEntity best=null; double c=Double.MAX_VALUE;
        for(var e:list){double d=player.squaredDistanceTo(e); if(d<c){c=d; best=e;}}
        return best;
    }
}
