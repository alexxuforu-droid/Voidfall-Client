package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.entity.LivingEntity;

public class CriticalsModule extends Module {
    public CriticalsModule() {
        super("Criticals", "Only attack when crit possible (!onGround + fall), packet crits", ModuleCategory.COMBAT);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("mode", "Mode", "Crit mode", new String[]{"Jump", "Packet", "Edit"}, 0));
        addSetting(ModuleSetting.number("range", "Range", "Attack range", 3, 6, 3));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Criticals enabled"); }

    @Override
    public void onDisable() {}

    @Override
    public void onTick() {
        if (player == null || client.world == null) return;
        var target = findTarget();
        if (target == null) return;
        if (player.getAttackCooldownProgress(0f) < 1f) return;
        boolean canCrit = !player.isOnGround() && player.getVelocity().y < 0 && !player.isTouchingWater();
        String mode = getDropdown("mode");
        if ("Packet".equals(mode)) {
            // Send position packet offset to fake fall
            if (client.getNetworkHandler() != null && player.isOnGround()) {
                client.getNetworkHandler().sendPacket(new net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket.PositionAndOnGround(
                    player.getX(), player.getY() + 0.05, player.getZ(), false
                ));
                client.getNetworkHandler().sendPacket(new net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket.PositionAndOnGround(
                    player.getX(), player.getY(), player.getZ(), false
                ));
                canCrit = true;
            }
        } else if ("Jump".equals(mode) && player.isOnGround()) {
            player.jump();
            return; // wait next tick to crit
        }
        if (canCrit) PlayerController.getInstance().attackEntity(target);
    }

    private LivingEntity findTarget() {
        var list = client.world.getEntitiesByClass(LivingEntity.class, player.getBoundingBox().expand(getNumber("range")), e -> e != player && e.isAlive());
        LivingEntity best=null; double c=Double.MAX_VALUE;
        for(var e:list){double d=player.squaredDistanceTo(e); if(d<c){c=d; best=e;}}
        return best;
    }
}
