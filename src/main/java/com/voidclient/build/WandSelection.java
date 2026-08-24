package com.voidclient.build;

import com.voidclient.VoidClientMod;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.BlockPos;

public class WandSelection {
    
    private static WandSelection instance;
    
    private BlockPos position1;
    private BlockPos position2;
    private boolean hasPosition1;
    private boolean hasPosition2;
    
    private WandSelection() {
        hasPosition1 = false;
        hasPosition2 = false;
    }
    
    public static WandSelection getInstance() {
        if (instance == null) {
            instance = new WandSelection();
        }
        return instance;
    }
    
    public void setPosition1(BlockPos pos) {
        position1 = pos;
        hasPosition1 = true;
        
        VoidClientMod.LOGGER.info("Position 1 set: " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ());
        
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player != null) {
            player.sendMessage(
                net.minecraft.text.Text.of("§5[Void] §7Position 1 set: " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ()),
                false
            );
        }
    }
    
    public void setPosition2(BlockPos pos) {
        position2 = pos;
        hasPosition2 = true;
        
        VoidClientMod.LOGGER.info("Position 2 set: " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ());
        
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player != null) {
            player.sendMessage(
                net.minecraft.text.Text.of("§5[Void] §7Position 2 set: " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ()),
                false
            );
        }
    }
    
    public void clearSelection() {
        position1 = null;
        position2 = null;
        hasPosition1 = false;
        hasPosition2 = false;
        
        VoidClientMod.LOGGER.info("Selection cleared");
    }
    
    public boolean hasSelection() {
        return hasPosition1 && hasPosition2;
    }
    
    public BlockPos getPosition1() {
        return position1;
    }
    
    public BlockPos getPosition2() {
        return position2;
    }
    
    public BlockPos getMinCorner() {
        if (!hasSelection()) return null;
        
        return new BlockPos(
            Math.min(position1.getX(), position2.getX()),
            Math.min(position1.getY(), position2.getY()),
            Math.min(position1.getZ(), position2.getZ())
        );
    }
    
    public BlockPos getMaxCorner() {
        if (!hasSelection()) return null;
        
        return new BlockPos(
            Math.max(position1.getX(), position2.getX()),
            Math.max(position1.getY(), position2.getY()),
            Math.max(position1.getZ(), position2.getZ())
        );
    }
    
    public int getWidthX() {
        if (!hasSelection()) return 0;
        return Math.abs(position2.getX() - position1.getX()) + 1;
    }
    
    public int getHeight() {
        if (!hasSelection()) return 0;
        return Math.abs(position2.getY() - position1.getY()) + 1;
    }
    
    public int getWidthZ() {
        if (!hasSelection()) return 0;
        return Math.abs(position2.getZ() - position1.getZ()) + 1;
    }
    
    public int getVolume() {
        return getWidthX() * getHeight() * getWidthZ();
    }
    
    public String getSelectionInfo() {
        if (!hasSelection()) {
            return "No selection";
        }
        
        return "Size: " + getWidthX() + "x" + getHeight() + "x" + getWidthZ() + 
               " (" + getVolume() + " blocks)";
    }
}
