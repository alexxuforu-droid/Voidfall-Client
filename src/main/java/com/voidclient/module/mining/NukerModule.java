package com.voidclient.module.mining;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PacketInterceptor;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

import java.util.concurrent.ConcurrentHashMap;

public class NukerModule extends Module {

    private int nukeCooldown = 0;
    private final ConcurrentHashMap<BlockPos, Integer> breakingBlocks = new ConcurrentHashMap<>();

    public NukerModule() {
        super("Nuker", "Destroy all blocks in radius instantly - configurable radius, filter, packet mode", ModuleCategory.MINING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("enabled", "Enabled", "Toggle nuker", false));
        addSetting(ModuleSetting.number("radius", "Radius", "Destroy radius (horizontal)", 1, 10, 6));
        addSetting(ModuleSetting.number("vertical", "Vertical", "Vertical radius (Y)", 1, 10, 4));
        addSetting(ModuleSetting.toggle("packet", "Packet Mode", "Use packet breaking (bypass server)", true));
        addSetting(ModuleSetting.dropdown("mode", "Mode", "Block selection mode",
            new String[]{"All", "Whitelist", "Blacklist", "Valuable Only"}, 0));
        addSetting(ModuleSetting.toggle("bedrock", "Bedrock", "Attempt to break bedrock", false));
        addSetting(ModuleSetting.toggle("chest", "Containers", "Break chests/barrels/shulkers", false));
        addSetting(ModuleSetting.number("delay", "Delay", "Ticks between nukes", 0, 10, 1));
        addSetting(ModuleSetting.number("maxPerTick", "Max/Tick", "Max blocks per tick", 1, 50, 10));
        addSetting(ModuleSetting.toggle("noGhost", "No Ghost", "Prevent ghost blocks", true));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Nuker enabled - Radius: " + getNumber("radius"));
        nukeCooldown = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Nuker disabled");
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (!getToggle("enabled")) return;
        if (nukeCooldown > 0) { nukeCooldown--; return; }

        World world = player.getWorld();
        if (world == null) return;

        int radius = getNumber("radius");
        int vertical = getNumber("vertical");
        int maxPerTick = getNumber("maxPerTick");
        int broken = 0;

        BlockPos playerPos = player.getBlockPos();

        for (int x = -radius; x <= radius && broken < maxPerTick; x++) {
            for (int y = -vertical; y <= vertical && broken < maxPerTick; y++) {
                for (int z = -radius; z <= radius && broken < maxPerTick; z++) {
                    BlockPos pos = playerPos.add(x, y, z);
                    BlockState state = world.getBlockState(pos);
                    
                    if (state.getBlock() == Blocks.AIR) continue;
                    if (!shouldBreak(state)) continue;

                    if (nukeBlock(pos)) {
                        broken++;
                    }
                }
            }
        }

        if (broken > 0) {
            nukeCooldown = getNumber("delay");
        }
    }

    private boolean shouldBreak(BlockState state) {
        String mode = getDropdown("mode");
        
        switch (mode) {
            case "All":
                return true;
            case "Whitelist":
                return true;
            case "Blacklist":
                return !isBlacklisted(state);
            case "Valuable Only":
                return isValuable(state);
        }
        return true;
    }

    private boolean isBlacklisted(BlockState state) {
        return state.getBlock() == Blocks.BEDROCK ||
               state.getBlock() == Blocks.OBSIDIAN ||
               state.getBlock() == Blocks.ENDER_CHEST ||
               state.getBlock() == Blocks.CHEST ||
               state.getBlock() == Blocks.BARREL ||
               state.getBlock() == Blocks.SHULKER_BOX ||
               state.getBlock() == Blocks.END_PORTAL_FRAME;
    }

    private boolean isValuable(BlockState state) {
        String name = state.getBlock().toString().toLowerCase();
        return name.contains("diamond") || name.contains("emerald") || 
               name.contains("ancient_debris") || name.contains("netherite") ||
               name.contains("gold") || name.contains("iron") ||
               name.contains("copper") || name.contains("redstone") ||
               name.contains("lapis") || name.contains("coal") ||
               name.contains("quartz");
    }

    private boolean nukeBlock(BlockPos pos) {
        World world = player.getWorld();
        if (world == null) return false;

        BlockState state = world.getBlockState(pos);
        if (state.getBlock() == Blocks.AIR) return false;

        if (!getToggle("bedrock") && state.getBlock() == Blocks.BEDROCK) return false;

        if (getToggle("packet")) {
            Direction dir = getDirectionToBlock(pos);
            PacketInterceptor.getInstance().injectOutgoing(new PlayerActionC2SPacket(
                PlayerActionC2SPacket.Action.START_DESTROY_BLOCK, pos, dir));
            PacketInterceptor.getInstance().injectOutgoing(new PlayerActionC2SPacket(
                PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK, pos, dir));
        } else {
            PlayerController.getInstance().breakBlock(pos);
        }

        player.swingHand(Hand.MAIN_HAND);
        com.voidclient.core.WorldScanner.getInstance().invalidateChunk(pos);
        return true;
    }

    private Direction getDirectionToBlock(BlockPos pos) {
        if (player == null) return Direction.NORTH;
        
        var eyePos = player.getEyePos();
        var blockCenter = net.minecraft.util.math.Vec3d.ofCenter(pos);
        var direction = blockCenter.subtract(eyePos);
        
        double absX = Math.abs(direction.x);
        double absY = Math.abs(direction.y);
        double absZ = Math.abs(direction.z);
        
        if (absY > absX && absY > absZ) {
            return direction.y > 0 ? Direction.UP : Direction.DOWN;
        } else if (absX > absZ) {
            return direction.x > 0 ? Direction.EAST : Direction.WEST;
        } else {
            return direction.z > 0 ? Direction.SOUTH : Direction.NORTH;
        }
    }
}