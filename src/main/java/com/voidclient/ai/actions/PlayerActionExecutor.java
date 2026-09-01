package com.voidclient.ai.actions;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

/**
 * ARTISAN Feature 1 (HANDS) — the generic player-verb executor.
 *
 * <p>»More actions for the AI… so it could do anything the player could
 * do.« Nine low-level verbs the LLM composes itself, exactly like a
 * player pressing buttons.</p>
 *
 * <p>THE STRUCTURAL SAFETY RULE (user decision 3): this class contains
 * NO import of the module registry, NO import of any module class, NO
 * enable path — nothing. The compile-time absence IS the guarantee
 * that full-auto AI can never touch a cheat module; a test reads this
 * file's source and fails the build if any such symbol appears.</p>
 *
 * <p>Every verb maps to a vanilla player-input path only. All defensive:
 * headless or missing-world calls return an error string, never throw.</p>
 */
public final class PlayerActionExecutor {

    private PlayerActionExecutor() {}

    /** Result of one verb: ok=true, or a player-readable reason. */
    public record Result(boolean ok, String reason) {
        public static Result done() { return new Result(true, "done"); }
        public static Result fail(String why) { return new Result(false, why); }
        /** True when the verb succeeded. */
        public boolean isOk() { return ok; }
    }

    // ---------------- the verbs ----------------

    /** ATTACK: swing at the entity under the crosshair (player left-click). */
    public static Result attack() {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (needsWorld(mc)) return Result.fail("not in a world");
            mc.interactionManager.attackEntity(mc.player, targetEntity(mc));
            mc.player.swingHand(net.minecraft.util.Hand.MAIN_HAND);
            return Result.done();
        } catch (Throwable t) {
            return Result.fail("attack failed: " + safeMsg(t));
        }
    }

    /** USE_ITEM: right-click the held item into the air (bow draw, bucket, eat). */
    public static Result useItem() {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (needsWorld(mc)) return Result.fail("not in a world");
            mc.interactionManager.interactItem(mc.player, net.minecraft.util.Hand.MAIN_HAND);
            return Result.done();
        } catch (Throwable t) {
            return Result.fail("use-item failed: " + safeMsg(t));
        }
    }

    /** INTERACT: right-click the block under the crosshair (door, lever, chest). */
    public static Result interact() {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (needsWorld(mc)) return Result.fail("not in a world");
            BlockHitResult hit = blockHit(mc);
            if (hit == null) return Result.fail("no block in reach");
            mc.interactionManager.interactBlock(mc.player, net.minecraft.util.Hand.MAIN_HAND, hit);
            mc.player.swingHand(net.minecraft.util.Hand.MAIN_HAND);
            return Result.done();
        } catch (Throwable t) {
            return Result.fail("interact failed: " + safeMsg(t));
        }
    }

    /** PLACE: place the held item as a block at explicit coords. */
    public static Result place(int x, int y, int z) {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (needsWorld(mc)) return Result.fail("not in a world");
            BlockPos pos = new BlockPos(x, y, z);
            // Only into replaceable blocks, like a real right-click.
            var state = mc.world.getBlockState(pos);
            if (!state.isReplaceable()) {
                return Result.fail("target block is not replaceable");
            }
            BlockHitResult hit = new BlockHitResult(
                Vec3d.ofCenter(pos), Direction.UP, pos, false);
            mc.interactionManager.interactBlock(mc.player, net.minecraft.util.Hand.MAIN_HAND, hit);
            mc.player.swingHand(net.minecraft.util.Hand.MAIN_HAND);
            return Result.done();
        } catch (Throwable t) {
            return Result.fail("place failed: " + safeMsg(t));
        }
    }

    /** DROP: drop the held item (allOfIt = ctrl-Q stack drop). */
    public static Result drop(boolean allOfIt) {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (needsWorld(mc)) return Result.fail("not in a world");
            var stack = mc.player.getMainHandStack();
            if (stack == null || stack.isEmpty()) return Result.fail("nothing held");
            mc.player.dropItem(stack, allOfIt, false);
            return Result.done();
        } catch (Throwable t) {
            return Result.fail("drop failed: " + safeMsg(t));
        }
    }

    /** SELECT_SLOT: hotbar 1-9 (0-indexed). */
    public static Result selectSlot(int slot) {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (needsWorld(mc)) return Result.fail("not in a world");
            if (slot < 0 || slot > 8) return Result.fail("hotbar slots are 0-8");
            mc.player.getInventory().selectedSlot = slot;
            return Result.done();
        } catch (Throwable t) {
            return Result.fail("select-slot failed: " + safeMsg(t));
        }
    }

    /** LOOK: turn the camera toward world coords (silent rotate, no packets spam). */
    public static Result look(int x, int y, int z) {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (needsWorld(mc)) return Result.fail("not in a world");
            ClientPlayerEntity p = mc.player;
            Vec3d eye = p.getEyePos();
            Vec3d to = new Vec3d(x + 0.5 - eye.x, y + 0.5 - eye.y, z + 0.5 - eye.z);
            double yaw = Math.toDegrees(Math.atan2(-to.z, to.x)) - 90.0;
            double horiz = Math.sqrt(to.x * to.x + to.z * to.z);
            double pitch = Math.toDegrees(-Math.atan2(to.y, horiz));
            p.setYaw((float) yaw);
            p.setPitch((float) Math.max(-90.0, Math.min(90.0, pitch)));
            return Result.done();
        } catch (Throwable t) {
            return Result.fail("look failed: " + safeMsg(t));
        }
    }

    /** JUMP: one jump poke (sustained ~5 ticks is the vanilla hop). */
    public static Result jump() {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (needsWorld(mc)) return Result.fail("not in a world");
            // Poke the input key state the way a keypress does.
            mc.options.jumpKey.setPressed(true);
            // A scheduled release next tick avoids a stuck-jump.
            net.minecraft.client.MinecraftClient.getInstance().execute(() ->
                mc.options.jumpKey.setPressed(false));
            return Result.done();
        } catch (Throwable t) {
            return Result.fail("jump failed: " + safeMsg(t));
        }
    }

    /** SNEAK toggle + SPRINT toggle: input-state pokes, not movement math. */
    public static Result setSneaking(boolean on) {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (needsWorld(mc)) return Result.fail("not in a world");
            mc.options.sneakKey.setPressed(on);
            return Result.done();
        } catch (Throwable t) {
            return Result.fail("sneak failed: " + safeMsg(t));
        }
    }

    public static Result setSprinting(boolean on) {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (needsWorld(mc)) return Result.fail("not in a world");
            mc.options.sprintKey.setPressed(on);
            return Result.done();
        } catch (Throwable t) {
            return Result.fail("sprint failed: " + safeMsg(t));
        }
    }

    // ---------------- helpers ----------------

    private static boolean needsWorld(MinecraftClient mc) {
        return mc == null || mc.player == null || mc.world == null || mc.interactionManager == null;
    }

    private static net.minecraft.entity.Entity targetEntity(MinecraftClient mc) {
        var hit = mc.crosshairTarget;
        if (hit instanceof EntityHitResult ehr) return ehr.getEntity();
        return null; // attackEntity handles null target = swing at air
    }

    private static BlockHitResult blockHit(MinecraftClient mc) {
        var hit = mc.crosshairTarget;
        if (hit instanceof BlockHitResult bhr) return bhr;
        return null;
    }

    private static String safeMsg(Throwable t) {
        String m = t.getMessage();
        return m == null ? t.getClass().getSimpleName() : m;
    }
}