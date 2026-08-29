package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

public class HitBoxModule extends Module {

    public HitBoxModule() {
        super("HitBox", "Expand entity hitboxes - hit through walls, behind you, huge range", ModuleCategory.COMBAT);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.slider("expand", "Expand", "Hitbox expansion multiplier", 1.0f, 10.0f, 3.0f, 0.1f));
        addSetting(ModuleSetting.toggle("allEntities", "All Entities", "Expand hitboxes for all entities (not just hostiles)", false));
        addSetting(ModuleSetting.toggle("players", "Players", "Expand player hitboxes", true));
        addSetting(ModuleSetting.toggle("mobs", "Mobs", "Expand mob hitboxes", true));
        addSetting(ModuleSetting.toggle("animals", "Animals", "Expand animal hitboxes", false));
        addSetting(ModuleSetting.toggle("throughWalls", "Through Walls", "Hit entities through walls", true));
        addSetting(ModuleSetting.number("wallThickness", "Wall Thickness", "Max blocks to hit through", 1, 5, 2));
        addSetting(ModuleSetting.toggle("visual", "Visual", "Show hitbox outlines", false));
        addSetting(ModuleSetting.slider("visualAlpha", "Visual Alpha", "Outline transparency", 0.1f, 1.0f, 0.3f, 0.05f));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("HitBox enabled: " + getSlider("expand") + "x");
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("HitBox disabled");
    }

    @Override
    public void onTick() {
        if (player == null || client.world == null) return;
    }

    public float getExpand() {
        return getSlider("expand");
    }

    public boolean shouldExpand(Entity entity) {
        if (entity == player) return false;
        if (!entity.isAlive()) return false;
        
        if (entity instanceof PlayerEntity) return getToggle("players");
        if (entity instanceof net.minecraft.entity.mob.Monster) return getToggle("mobs");
        if (entity instanceof net.minecraft.entity.passive.PassiveEntity) return getToggle("animals");
        return getToggle("allEntities");
    }

    public Box getExpandedBox(Entity entity) {
        if (!shouldExpand(entity)) return entity.getBoundingBox();
        
        float expand = getExpand();
        if (expand <= 1.0f) return entity.getBoundingBox();
        
        Box box = entity.getBoundingBox();
        double expandAmount = (expand - 1.0) * 0.5;
        return box.expand(expandAmount);
    }

    public boolean canHitThroughWalls(Entity entity) {
        return getToggle("throughWalls") && shouldExpand(entity);
    }

    public int getWallThickness() {
        return getNumber("wallThickness");
    }
}