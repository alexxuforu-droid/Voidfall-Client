package com.voidclient.module.safety;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.math.Vec3d;

public class NoFallModule extends Module {

    private int fallsPrevented = 0;
    private double lastY;
    private boolean wasFalling = false;
    private int groundTicks = 0;

    public NoFallModule() {
        super("No Fall", "Watches your fall state every tick and cancels fall damage using one of seven methods — packet spoofing, motion manipulation, ground-state spoofing, or placing water, hay, slime, or a boat below you; counts each prevented fall and can cap the protection at a maximum fall distance", ModuleCategory.SAFETY);
    }

    @Override
    protected void registerSettings() {
        // 7.0.0 P0.1: the internal "enabled" toggle is DELETED — the UI
        // toggle is the one true toggle (the old duplicate defaulted true
        // but showed as a second switch in the settings panel, lying about
        // there being two ways to turn the module off).
        addSetting(ModuleSetting.dropdown("mode", "Mode", "No fall mode",
            new String[]{"Packet", "Motion", "Spoof", "Water", "Haybale", "Slime", "Boat"}, 0));
        addSetting(ModuleSetting.number("maxFallDistance", "Max Fall Distance", "Maximum fall distance to prevent (0 = unlimited)", 0, 256, 0));
        addSetting(ModuleSetting.toggle("onlyWhenFalling", "Only When Falling", "Only activate when actually falling", true));
        addSetting(ModuleSetting.toggle("resetFallDistance", "Reset Fall Distance", "Reset fall distance on ground", true));
        addSetting(ModuleSetting.number("packetDelay", "Packet Delay", "Ticks between spoof packets", 1, 10, 2));
        // 5.1.0: power scaling — higher power = tighter packet cadence.
        addSetting(ModuleSetting.toggle("powerScale", "Power Scaled Packets", "Higher power levels spoof faster (P5 = every tick)", true));
    }

    @Override
    protected void registerDependencies() {
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("No Fall enabled");
        fallsPrevented = 0;
        lastY = 0;
        wasFalling = false;
        groundTicks = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("No Fall disabled. Falls prevented: " + fallsPrevented);
    }

    @Override
    protected boolean tickEveryTick() { return true; } // 7.0.0 P0.6: fall damage waits for no throttle

    @Override
    public void onTick() {
        var client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) return;

        ClientPlayerEntity player = client.player;
        double currentY = player.getY();
        boolean onGround = player.isOnGround();
        boolean falling = !onGround && player.getVelocity().y < -0.1;

        if (getToggle("onlyWhenFalling") && !falling) {
            if (onGround) groundTicks++;
            else groundTicks = 0;
            lastY = currentY;
            wasFalling = false;
            return;
        }

        if (falling && !wasFalling) {
            lastY = currentY;
            wasFalling = true;
        }

        if (onGround && wasFalling) {
            double fallDistance = lastY - currentY;
            if (getNumber("maxFallDistance") > 0 && fallDistance > getNumber("maxFallDistance")) {
                lastY = currentY;
                wasFalling = false;
                groundTicks = 0;
                return;
            }

            preventFallDamage(client, player, fallDistance);
            fallsPrevented++;
            wasFalling = false;
            groundTicks = 0;
        }

        if (onGround) {
            groundTicks++;
            if (getToggle("resetFallDistance") && groundTicks > 20) {
                // 6.0.0: the FIXED fall-distance setter (the old direct
                // reflection targeted LivingEntity — the field lives on
                // Entity in 1.21.1 — and silently did nothing, ever).
                com.voidclient.core.CombatPackets.setFallDistance(player, 0f);
            }
        } else {
            groundTicks = 0;
        }

        lastY = currentY;
    }

    private void preventFallDamage(MinecraftClient client, ClientPlayerEntity player, double fallDistance) {
        String mode = getDropdown("mode");

        switch (mode) {
            case "Packet" -> preventFallPacket(client, player);
            case "Motion" -> preventFallMotion(client, player);
            case "Spoof" -> preventFallSpoof(client, player);
            case "Water" -> placeWater(client, player);
            case "Haybale" -> placeHaybale(client, player);
            case "Slime" -> placeSlime(client, player);
            case "Boat" -> placeBoat(client, player);
        }
    }

    private void preventFallPacket(MinecraftClient client, ClientPlayerEntity player) {
        player.networkHandler.sendPacket(new PlayerMoveC2SPacket.OnGroundOnly(true));
    }

    private void preventFallMotion(MinecraftClient client, ClientPlayerEntity player) {
        player.setVelocity(player.getVelocity().x, 0, player.getVelocity().z);
        player.fallDistance = 0f;
    }

    private void preventFallSpoof(MinecraftClient client, ClientPlayerEntity player) {
        if (client.world == null) return;

        double x = player.getX();
        double y = player.getY();
        double z = player.getZ();

        // 5.1.0: spoof burst count scales with power (P1 = 3 pairs,
        // P5 = 8 pairs — the server's fall tracker can't keep up).
        int bursts = getToggle("powerScale")
            ? Math.min(8, powerScale(3, 1)) : 3;
        for (int i = 0; i < bursts; i++) {
            player.networkHandler.sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(x, y + 0.01, z, true));
            player.networkHandler.sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(x, y, z, true));
        }
        player.fallDistance = 0f;
    }

    private void placeWater(MinecraftClient client, ClientPlayerEntity player) {
        if (client.player == null || client.interactionManager == null) return;
        
        var inv = player.getInventory();
        for (int i = 0; i < 9; i++) {
            var stack = inv.getStack(i);
            if (stack.getItem() == net.minecraft.item.Items.WATER_BUCKET) {
                int prevSlot = inv.selectedSlot;
                inv.selectedSlot = i;
                client.interactionManager.interactBlock(player, net.minecraft.util.Hand.MAIN_HAND, 
                    new net.minecraft.util.hit.BlockHitResult(player.getPos(), net.minecraft.util.math.Direction.DOWN, player.getBlockPos(), false));
                inv.selectedSlot = prevSlot;
                break;
            }
        }
    }

    private void placeHaybale(MinecraftClient client, ClientPlayerEntity player) {
        placeBlockBelow(client, player, net.minecraft.item.Items.HAY_BLOCK);
    }

    private void placeSlime(MinecraftClient client, ClientPlayerEntity player) {
        placeBlockBelow(client, player, net.minecraft.item.Items.SLIME_BLOCK);
    }

    private void placeBoat(MinecraftClient client, ClientPlayerEntity player) {
        if (client.player == null || client.interactionManager == null) return;
        
        var inv = player.getInventory();
        for (int i = 0; i < 9; i++) {
            var stack = inv.getStack(i);
            if (stack.getItem() == net.minecraft.item.Items.OAK_BOAT || 
                stack.getItem() == net.minecraft.item.Items.SPRUCE_BOAT ||
                stack.getItem() == net.minecraft.item.Items.BIRCH_BOAT ||
                stack.getItem() == net.minecraft.item.Items.JUNGLE_BOAT ||
                stack.getItem() == net.minecraft.item.Items.ACACIA_BOAT ||
                stack.getItem() == net.minecraft.item.Items.DARK_OAK_BOAT ||
                stack.getItem() == net.minecraft.item.Items.MANGROVE_BOAT ||
                stack.getItem() == net.minecraft.item.Items.CHERRY_BOAT) {
                int prevSlot = inv.selectedSlot;
                inv.selectedSlot = i;
                client.interactionManager.interactBlock(player, net.minecraft.util.Hand.MAIN_HAND,
                    new net.minecraft.util.hit.BlockHitResult(player.getPos().add(0, -1, 0), net.minecraft.util.math.Direction.UP, player.getBlockPos().down(), false));
                inv.selectedSlot = prevSlot;
                break;
            }
        }
    }

    private void placeBlockBelow(MinecraftClient client, ClientPlayerEntity player, net.minecraft.item.Item item) {
        if (client.player == null || client.interactionManager == null) return;
        
        var inv = player.getInventory();
        for (int i = 0; i < 9; i++) {
            var stack = inv.getStack(i);
            if (stack.getItem() == item) {
                int prevSlot = inv.selectedSlot;
                inv.selectedSlot = i;
                client.interactionManager.interactBlock(player, net.minecraft.util.Hand.MAIN_HAND,
                    new net.minecraft.util.hit.BlockHitResult(player.getPos().add(0, -1, 0), net.minecraft.util.math.Direction.UP, player.getBlockPos().down(), false));
                inv.selectedSlot = prevSlot;
                break;
            }
        }
    }

    public int getFallsPrevented() { return fallsPrevented; }
}