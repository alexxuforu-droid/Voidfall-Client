package com.voidclient.build;

import com.voidclient.VoidClientMod;
import net.minecraft.block.BlockState;
import net.minecraft.item.Item;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

public class WandItem extends Item {
    
    public WandItem(Settings settings) {
        super(settings);
    }
    
    @Override
    public ActionResult useOnBlock(ItemUsageContext context) {
        World world = context.getWorld();
        BlockPos pos = context.getBlockPos();
        Hand hand = context.getHand();
        
        if (world.isClient()) {
            WandSelection selection = WandSelection.getInstance();
            
            if (hand == Hand.MAIN_HAND) {
                // Left click = Position 1
                selection.setPosition1(pos);
            } else {
                // Right click = Position 2
                selection.setPosition2(pos);
            }
        }
        
        return ActionResult.success(world.isClient());
    }
}
