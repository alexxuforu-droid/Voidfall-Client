package com.voidclient.module.movement;

import com.voidclient.VoidClientMod;
import com.voidclient.core.Placement;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/**
 * Scaffold — 7.0.0 EVENT HORIZON: rebuilt from the raycast up.
 *
 * <p>The audit found it could never bridge: the onGround gate returned
 * early — but you're ON the ground while walking a bridge — so it only
 * ever placed mid-jump; the fabricated BlockHitResult(air, UP) made
 * the game resolve the placement at the ADJACENT cell (inside the
 * player), which the server rejects; and 4 of 5 settings were never
 * read.</p>
 *
 * <p>Now: the gap AHEAD-BELOW is resolved through
 * {@link Placement#resolve} (real eye→support-face raycast), placement
 * happens while walking (bridging!) with the Expand lookahead and a
 * real Tower mode.</p>
 */
public class ScaffoldModule extends Module {

    private int placeCooldown = 0;

    public ScaffoldModule() {
        super("Scaffold", "Auto-places blocks under your feet while walking (bridging), with a look-ahead Expand mode and a jump Tower mode; raycast-accurate placement so blocks land exactly where drawn", ModuleCategory.MOVEMENT);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("mode", "Mode", "Placement strategy",
            new String[]{"Normal", "Expand", "Tower"}, 0));
        addSetting(ModuleSetting.number("radius", "Radius", "Expand mode: look-ahead distance in blocks", 1, 5, 2));
        addSetting(ModuleSetting.toggle("tower", "Tower Assist", "Also place under feet when jumping (gain height)", true));
        addSetting(ModuleSetting.toggle("rotate", "Rotate", "Server-side rotation toward placement target", false));
        addSetting(ModuleSetting.number("placeDelay", "Place Delay", "Ticks between placements", 1, 10, 2));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Scaffold enabled (raycast-accurate)");
        placeCooldown = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Scaffold disabled");
    }

    @Override
    public void onTick() {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity player = mc.player;
        if (player == null || mc.world == null) return;

        if (placeCooldown > 0) {
            placeCooldown--;
            return;
        }

        String mode = getDropdown("mode");
        BlockPos gap = null;

        switch (mode) {
            case "Normal" -> gap = bridgingGap(player, 1);
            case "Expand" -> {
                // Look ahead: find the FURTHEST gap within radius —
                // place early so you never outrun the bridge.
                for (int r = Math.min(getNumber("radius"), 5); r >= 1; r--) {
                    BlockPos g = bridgingGap(player, r);
                    if (g != null) { gap = g; break; }
                }
            }
            case "Tower" -> {
                // Towering: straight down while jumping.
                gap = straightDownGap(player);
            }
        }

        // Tower-assist: even in Normal/Expand, catch under-feet while airborne.
        if (gap == null && getToggle("tower") && !player.isOnGround()) {
            gap = straightDownGap(player);
        }

        if (gap == null) return;

        // Resolve a REAL placement: eye raycast to the support face.
        Placement.Resolved r = Placement.resolve(player, gap);
        if (r == null) return;

        // Select a real block (no torches/flowers).
        int slot = Placement.selectPlaceable(player);
        if (slot < 0) return;

        // Optional server-side rotation to the click point.
        if (getToggle("rotate")) {
            Vec3d cp = r.clickPoint();
            double dx = cp.x - player.getEyePos().x;
            double dy = cp.y - player.getEyePos().y;
            double dz = cp.z - player.getEyePos().z;
            double horiz = Math.sqrt(dx * dx + dz * dz);
            float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90);
            float pitch = (float) -Math.toDegrees(Math.atan2(dy, horiz));
            try {
                player.networkHandler.sendPacket(
                    new net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket.LookAndOnGround(
                        yaw, pitch, player.isOnGround()));
            } catch (Exception ignored) {}
        }

        // THE placement — the resolver's real BlockHitResult.
        try {
            mc.interactionManager.interactBlock(player, Hand.MAIN_HAND, r.hit());
            player.swingHand(Hand.MAIN_HAND);
            placeCooldown = Math.max(1, getNumber("placeDelay"));
        } catch (Exception e) {
            VoidClientMod.LOGGER.debug("[Scaffold] place failed: " + e.getMessage());
        }
    }

    /** The bridging gap r blocks ahead-below (air at foot level, ground beneath). */
    private BlockPos bridgingGap(ClientPlayerEntity player, int ahead) {
        try {
            var look = player.getRotationVec(1.0f);
            // Normalize horizontal direction.
            double hx = look.x, hz = look.z;
            double len = Math.sqrt(hx * hx + hz * hz);
            if (len < 0.01) return null;
            hx /= len; hz /= len;

            BlockPos target = BlockPos.ofFloored(
                player.getX() + hx * (0.4 + ahead * 0.9),
                player.getY() - 0.6,
                player.getZ() + hz * (0.4 + ahead * 0.9));

            if (!player.getWorld().getBlockState(target).isAir()) return null;
            // Must have a support face (something non-air below or beside it).
            BlockPos below = target.down();
            BlockState belowState = player.getWorld().getBlockState(below);
            if (!belowState.isAir()) return target;
            // Diagonal-approach support: the block one further ahead.
            int stepX = (int) Math.signum(hx);
            int stepZ = (int) Math.signum(hz);
            BlockPos further = target.add(stepX, 0, stepZ);
            if (!player.getWorld().getBlockState(further.down()).isAir()) return target;
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    /** The straight-down gap for towering/airborne catch. */
    private BlockPos straightDownGap(ClientPlayerEntity player) {
        BlockPos under = player.getBlockPos().down();
        return player.getWorld().getBlockState(under).isAir() ? under : null;
    }
}
