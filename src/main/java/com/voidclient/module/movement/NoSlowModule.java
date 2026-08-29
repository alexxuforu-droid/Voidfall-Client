package com.voidclient.module.movement;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Item;
import net.minecraft.item.Items;

public class NoSlowModule extends Module {

    public NoSlowModule() {
        super("NoSlow", "Negate slowdown from soul sand, cobweb, honey, sneaking, eating", ModuleCategory.MOVEMENT);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("soulSand", "Soul Sand", "Negate soul sand slowdown", true));
        addSetting(ModuleSetting.toggle("cobweb", "Cobweb", "Negate cobweb slowdown", true));
        addSetting(ModuleSetting.toggle("honey", "Honey Block", "Negate honey block slowdown", true));
        addSetting(ModuleSetting.toggle("sweetBerry", "Sweet Berry Bush", "Negate sweet berry slowdown", true));
        addSetting(ModuleSetting.toggle("sneak", "Sneak", "Full speed while sneaking", true));
        addSetting(ModuleSetting.toggle("eating", "Eating", "Full speed while eating/drinking", true));
        addSetting(ModuleSetting.toggle("usingItem", "Using Item", "Full speed while using items (bow, shield, etc.)", true));
        addSetting(ModuleSetting.toggle("blocking", "Blocking", "Full speed while blocking with shield", true));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("NoSlow enabled");
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("NoSlow disabled");
    }

    @Override
    public void onTick() {
        // Config holder - actual slowdown prevention via mixin
    }

    public static boolean isOnSlowdownBlock() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null) return false;
        
        BlockPos pos = mc.player.getBlockPos().down();
        BlockState state = mc.world.getBlockState(pos);
        
        return state.isOf(Blocks.SOUL_SAND) 
            || state.isOf(Blocks.SOUL_SOIL)
            || state.isOf(Blocks.COBWEB)
            || state.isOf(Blocks.HONEY_BLOCK)
            || state.isOf(Blocks.SWEET_BERRY_BUSH);
    }

    public static boolean isUsingSlowdownItem() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return false;
        
        ItemStack stack = mc.player.getActiveItem();
        if (stack.isEmpty()) return false;
        
        Item item = stack.getItem();
        return item == Items.BOW 
            || item == Items.CROSSBOW
            || item == Items.SHIELD
            || item == Items.SPYGLASS
            || item == Items.COOKED_BEEF
            || item == Items.COOKED_CHICKEN
            || item == Items.COOKED_COD
            || item == Items.COOKED_MUTTON
            || item == Items.COOKED_PORKCHOP
            || item == Items.COOKED_RABBIT
            || item == Items.COOKED_SALMON
            || item == Items.BREAD
            || item == Items.COOKIE
            || item == Items.APPLE
            || item == Items.GOLDEN_APPLE
            || item == Items.ENCHANTED_GOLDEN_APPLE
            || item == Items.HONEY_BOTTLE
            || item == Items.POTION;
    }
}