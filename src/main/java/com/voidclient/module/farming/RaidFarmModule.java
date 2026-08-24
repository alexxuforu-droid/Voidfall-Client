package com.voidclient.module.farming;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.village.raid.Raid;

public class RaidFarmModule extends Module {
    private int waveCooldown = 0;

    public RaidFarmModule() {
        super("Raid Farm", "Trigger raid via bad omen, manage waves, collect drops", ModuleCategory.FARMING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("villagerRange", "Villager Range", "Range to find villager for omen", 8, 24, 12));
        addSetting(ModuleSetting.toggle("autoTrigger", "Auto Trigger", "Auto trigger with omen", true));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Raid Farm enabled"); waveCooldown=0; }

    @Override
    public void onDisable() {}

    @Override
    public void onTick() {
        if (player == null || client.world == null) return;
        if (waveCooldown>0){waveCooldown--; return;}
        boolean hasOmen = player.hasStatusEffect(StatusEffects.BAD_OMEN) || player.hasStatusEffect(StatusEffects.TRIAL_OMEN);
        if (!hasOmen && getToggle("autoTrigger")) {
            // Find villager to get omen via raid captain kill — simplified: just notify
            if (tickCounter % 200 ==0) player.sendMessage(net.minecraft.text.Text.of("§e[Raid] Need Bad Omen — kill raid captain"), true);
            return;
        }
        if (hasOmen) {
            var villagers = client.world.getEntitiesByClass(net.minecraft.entity.passive.VillagerEntity.class, player.getBoundingBox().expand(getNumber("villagerRange")), e->e.isAlive());
            if (!villagers.isEmpty()) {
                var village = villagers.get(0).getBlockPos();
                if (!player.getBlockPos().isWithinDistance(village, 16)) {
                    var dir = new net.minecraft.util.math.Vec3d(village.getX()-player.getX(), 0, village.getZ()-player.getZ()).normalize().multiply(0.3);
                    player.setVelocity(dir.x, player.getVelocity().y, dir.z);
                } else {
                    // In village, handle waves: prioritize vex/ravager
                    var vex = client.world.getEntitiesByClass(net.minecraft.entity.mob.VexEntity.class, player.getBoundingBox().expand(16), e->e.isAlive());
                    if (!vex.isEmpty()) {
                        com.voidclient.core.PlayerController.getInstance().attackEntity(vex.get(0));
                    }
                    var ravager = client.world.getEntitiesByClass(net.minecraft.entity.mob.RavagerEntity.class, player.getBoundingBox().expand(16), e->e.isAlive());
                    if (!ravager.isEmpty()) com.voidclient.core.PlayerController.getInstance().attackEntity(ravager.get(0));
                    waveCooldown = 40;
                }
            }
        }
        // Collect drops: totems/emeralds after wave
        var items = client.world.getEntitiesByClass(net.minecraft.entity.ItemEntity.class, player.getBoundingBox().expand(8), e->e.isAlive());
        for (var item : items) {
            String id = net.minecraft.registry.Registries.ITEM.getId(item.getStack().getItem()).getPath();
            if (id.contains("totem") || id.contains("emerald") || id.contains("saddle")) {
                // Move to collect
                var dir = item.getPos().subtract(player.getPos()).normalize().multiply(0.2);
                player.setVelocity(dir.x, player.getVelocity().y, dir.z);
                break;
            }
        }
    }
}
