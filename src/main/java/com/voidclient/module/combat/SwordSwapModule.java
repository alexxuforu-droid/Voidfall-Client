package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.core.ToolManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

public class SwordSwapModule extends Module {
    private int cooldown = 0;

    public SwordSwapModule() {
        super("Sword Swap", "Hotbar scan for highest DPS sword vs target armor, auto-switch mid-combat", ModuleCategory.COMBAT);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("range", "Range", "Scan range for target", 4, 8, 5));
        addSetting(ModuleSetting.toggle("considerEnchants", "Consider Enchants", "Score includes enchantments", true));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Sword Swap enabled"); }

    @Override
    public void onDisable() {}

    @Override
    public void onTick() {
        if (player == null || client.world == null) return;
        if (cooldown > 0) { cooldown--; return; }
        var target = findTarget();
        if (target == null) return;
        int bestSlot = -1;
        double bestScore = -1;
        for (int i=0;i<9;i++) {
            ItemStack stack = player.getInventory().getStack(i);
            if (stack.isEmpty()) continue;
            String n = stack.getItem().toString().toLowerCase();
            if (!n.contains("sword") && !n.contains("axe")) continue;
            double score = scoreWeapon(stack, target);
            if (score > bestScore) { bestScore = score; bestSlot = i; }
        }
        if (bestSlot != -1 && bestSlot != player.getInventory().selectedSlot) {
            player.getInventory().selectedSlot = bestSlot;
            cooldown = 10;
        }
    }

    private double scoreWeapon(ItemStack stack, LivingEntity target) {
        double base = 0;
        if (stack.isOf(Items.NETHERITE_SWORD)) base = 8;
        else if (stack.isOf(Items.DIAMOND_SWORD)) base = 7;
        else if (stack.isOf(Items.IRON_SWORD)) base = 6;
        else if (stack.isOf(Items.NETHERITE_AXE)) base = 9;
        else if (stack.isOf(Items.DIAMOND_AXE)) base = 8.5;
        else base = 5;
        if (getToggle("considerEnchants")) {
            try {
                var enchants = stack.getEnchantments();
                // Simplified: each enchant level adds 0.5
                base += enchants.getSize() * 0.5;
            } catch (Exception ignored) {}
        }
        // Target armor adjustment: axe better vs shield, sword better otherwise
        if (target.isBlocking() && stack.getItem().toString().toLowerCase().contains("axe")) base += 2;
        return base;
    }

    private LivingEntity findTarget() {
        var list = client.world.getEntitiesByClass(LivingEntity.class, player.getBoundingBox().expand(getNumber("range")), e -> e != player && e.isAlive());
        LivingEntity best=null; double c=Double.MAX_VALUE;
        for(var e:list){double d=player.squaredDistanceTo(e); if(d<c){c=d; best=e;}}
        return best;
    }
}
