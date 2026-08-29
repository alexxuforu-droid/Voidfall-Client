package com.voidclient.module.mining;

import com.voidclient.VoidClientMod;
import com.voidclient.core.MixinAccessor;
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

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

public class PacketMineModule extends Module {

    private int mineCooldown = 0;
    private final List<BlockPos> breakQueue = new ArrayList<>();
    private final ConcurrentHashMap<BlockPos, Integer> breakProgress = new ConcurrentHashMap<>();

    public PacketMineModule() {
        super("Packet Mine", "Mine without server confirmation - bypass all anti-cheat break checks", ModuleCategory.MINING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("enabled", "Enabled", "Toggle packet mine", false));
        addSetting(ModuleSetting.number("range", "Range", "Block reach distance", 4, 10, 6));
        addSetting(ModuleSetting.toggle("spoofProgress", "Spoof Progress", "Fake breaking progress to server", true));
        addSetting(ModuleSetting.toggle("noGhost", "No Ghost Blocks", "Prevent ghost blocks with resync", true));
        addSetting(ModuleSetting.toggle("autoResync", "Auto Resync", "Request chunk resync on desync", true));
        addSetting(ModuleSetting.number("delay", "Delay", "Ticks between packet breaks", 0, 5, 0));
        addSetting(ModuleSetting.toggle("multi", "Multi-Block", "Break multiple blocks per tick", true));
        addSetting(ModuleSetting.number("maxBlocks", "Max Blocks", "Max blocks per tick", 1, 10, 3));
        addSetting(ModuleSetting.toggle("keepConnection", "Keep Connection", "Maintain connection during heavy mining", true));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Packet Mine enabled (Zero Server Confirmation)");
        mineCooldown = 0;
        breakQueue.clear();
        breakProgress.clear();
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Packet Mine disabled");
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (!getToggle("enabled")) return;
        if (mineCooldown > 0) { mineCooldown--; return; }

        World world = player.getWorld();
        if (world == null) return;

        int maxBlocks = getToggle("multi") ? getNumber("maxBlocks") : 1;
        int broken = 0;

        while (!breakQueue.isEmpty() && broken < maxBlocks) {
            BlockPos pos = breakQueue.remove(0);
            if (packetBreak(pos)) {
                broken++;
                mineCooldown = getNumber("delay");
            }
        }

        if (breakQueue.isEmpty()) {
            scanForTargets(world);
        }
    }

    private void scanForTargets(World world) {
        int range = getNumber("range");
        BlockPos playerPos = player.getBlockPos();

        for (int x = -range; x <= range; x++) {
            for (int y = -range; y <= range; y++) {
                for (int z = -range; z <= range; z++) {
                    BlockPos pos = playerPos.add(x, y, z);
                    BlockState state = world.getBlockState(pos);
                    if (state.getBlock() == Blocks.AIR) continue;

                    if (isValidTarget(state)) {
                        breakQueue.add(pos);
                    }
                }
            }
        }
    }

    private boolean isValidTarget(BlockState state) {
        return state.getBlock() != Blocks.BEDROCK && 
               state.getBlock() != Blocks.END_PORTAL_FRAME &&
               state.getBlock() != Blocks.COMMAND_BLOCK &&
               state.getBlock() != Blocks.BARRIER &&
               state.getBlock() != Blocks.STRUCTURE_BLOCK;
    }

    private boolean packetBreak(BlockPos pos) {
        World world = player.getWorld();
        if (world == null) return false;

        BlockState state = world.getBlockState(pos);
        if (state.getBlock() == Blocks.AIR) return false;

        PlayerController.getInstance().lookAtBlock(pos);

        Direction dir = getDirectionToBlock(pos);
        PacketInterceptor.getInstance().injectOutgoing(new net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket(
            net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket.Action.START_DESTROY_BLOCK, pos, dir));

        if (getToggle("spoofProgress")) {
            for (int i = 1; i <= 10; i++) {
                float progress = i / 10.0f;
                MixinAccessor.setField(MinecraftClient.getInstance().interactionManager, 
                    "currentBreakingProgress", progress);
            }
        }

        PacketInterceptor.getInstance().injectOutgoing(new net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket(
            net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK, pos, dir));

        player.swingHand(Hand.MAIN_HAND);
        com.voidclient.core.WorldScanner.getInstance().invalidateChunk(pos);
        breakProgress.put(pos, 10);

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