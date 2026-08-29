package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.core.MixinAccessor;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

public class KillAuraModule extends Module {

    private final List<LivingEntity> targets = new ArrayList<>();
    private LivingEntity currentTarget = null;
    private int attackCooldown = 0;
    private int targetSwitchCooldown = 0;
    private int swingCooldown = 0;
    private float rotationYaw = 0;
    private float rotationPitch = 0;
    private final ConcurrentHashMap<LivingEntity, Vec3d[]> backtrackPositions = new ConcurrentHashMap<>();
    private Vec3d lastPlayerPos = Vec3d.ZERO;
    private long lastAttackTime = 0;

    public KillAuraModule() {
        super("Kill Aura", "Ultimate multi-target auto-attack with silent rotation, hitbox expansion, backtrack, force-crit, auto-block, target prediction", ModuleCategory.COMBAT);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("range", "Range", "Max attack distance", 3, 10, 5));
        addSetting(ModuleSetting.number("fov", "FOV", "Max angle from crosshair", 10, 360, 180));
        addSetting(ModuleSetting.number("aps", "APS", "Attacks per second per target", 1, 40, 20));
        addSetting(ModuleSetting.toggle("wallCheck", "Wall Check", "Require line of sight to target", true));
        addSetting(ModuleSetting.toggle("silent", "Silent Rotation", "Server-side only rotation packets", true));
        addSetting(ModuleSetting.slider("rotationSpeed", "Rotation Speed", "Smooth rotation speed (0 = instant)", 0.1f, 1.0f, 0.3f, 0.05f));
        addSetting(ModuleSetting.toggle("autoSwitch", "Auto Switch", "Switch to best weapon", true));
        addSetting(ModuleSetting.number("switchDelay", "Switch Delay", "Ticks before switching target", 0, 100, 5));
        addSetting(ModuleSetting.toggle("multiAura", "MultiAura", "Attack multiple targets per tick", true));
        addSetting(ModuleSetting.number("maxTargets", "Max Targets", "Maximum targets per tick", 1, 20, 5));
        addSetting(ModuleSetting.toggle("forceCrit", "Force Crit", "Force critical hits every attack", true));
        addSetting(ModuleSetting.toggle("backtrack", "Backtrack", "Hit entities at previous positions", true));
        addSetting(ModuleSetting.number("backtrackTicks", "Backtrack Ticks", "Ticks to look back", 1, 10, 5));
        addSetting(ModuleSetting.toggle("hitbox", "Hitbox Expansion", "Expand target hitboxes", true));
        addSetting(ModuleSetting.slider("hitboxSize", "Hitbox Size", "Hitbox expansion multiplier", 1.0f, 6.0f, 3.0f, 0.1f));
        addSetting(ModuleSetting.toggle("autoBlock", "Auto Block", "Auto shield block when not attacking", true));
        addSetting(ModuleSetting.toggle("throughWalls", "Through Walls", "Hit through 1-2 block walls", false));
        addSetting(ModuleSetting.toggle("predictMovement", "Predict Movement", "Predict target movement for aim", true));
        addSetting(ModuleSetting.dropdown("targetPriority", "Target Priority", "Target selection mode",
            new String[]{"Distance", "Health", "Threat", "Angle"}, 0));
        addSetting(ModuleSetting.toggle("swing", "Swing Animation", "Show swing animation client-side", true));
        addSetting(ModuleSetting.toggle("raycast", "Raycast Check", "Validate hit with raycast", true));
        addSetting(ModuleSetting.toggle("antiAim", "Anti Aim", "Randomize rotation to bypass anti-cheat", false));
        addSetting(ModuleSetting.number("hitsPerTarget", "Hits Per Target", "Hits before switching target", 1, 10, 3));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Kill Aura (Ultimate) enabled");
        targets.clear();
        attackCooldown = 0;
        targetSwitchCooldown = 0;
        swingCooldown = 0;
        rotationYaw = 0;
        rotationPitch = 0;
    }

    @Override
    public void onDisable() {
        targets.clear();
        currentTarget = null;
        attackCooldown = 0;
        targetSwitchCooldown = 0;
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player != null) {
            player.getAbilities().allowFlying = false;
        }
    }

    @Override
    public void onTick() {
        if (player == null || client.world == null) return;

        // Store backtrack positions
        if (getToggle("backtrack")) {
            storeBacktrackPositions();
        }

        // Find targets
        targets.clear();
        findTargets();

        if (targets.isEmpty()) {
            currentTarget = null;
            return;
        }

        // Sort by priority
        sortTargets();

        // Select best target
        currentTarget = targets.isEmpty() ? null : targets.get(0);
        if (currentTarget == null) return;

        // Attack logic
        if (attackCooldown > 0) attackCooldown--;
        if (targetSwitchCooldown > 0) targetSwitchCooldown--;
        if (swingCooldown > 0) swingCooldown--;

        // Check if current target is valid
        if (!isValidTarget(currentTarget)) {
            currentTarget = null;
            targetSwitchCooldown = 0;
            return;
        }

        // Attack timing
        int aps = getNumber("aps");
        int minTicks = Math.max(1, 20 / aps);
        if (attackCooldown > 0) return;

        if (player.getAttackCooldownProgress(0f) < 1f) return;

        // Auto weapon switch
        if (getToggle("autoSwitch")) {
            switchToBestWeapon();
        }

        // Attack current target
        attackTarget(currentTarget);
        attackCooldown = Math.max(1, 20 / getNumber("aps"));

        // Target switching
        if (getToggle("multiAura") && targetSwitchCooldown <= 0) {
            targetSwitchCooldown = getNumber("switchDelay");
            if (targets.size() > 1) {
                // Rotate to next target
                int idx = targets.indexOf(currentTarget);
                if (idx >= 0 && idx < targets.size() - 1) {
                    currentTarget = targets.get(idx + 1);
                }
            }
        }
    }

    private void attackTarget(LivingEntity target) {
        if (target == null || !target.isAlive()) return;

        // Calculate rotation
        Vec3d targetPos = getTargetHitPos(target);
        Vec3d eyePos = player.getEyePos();
        double dx = targetPos.x - eyePos.x;
        double dy = targetPos.y - eyePos.y;
        double dz = targetPos.z - eyePos.z;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        double yaw = Math.toDegrees(Math.atan2(dz, dx)) - 90;
        double pitch = -Math.toDegrees(Math.atan2(dy, horiz));
        float serverYaw = (float) yaw;
        float serverPitch = (float) Math.max(-90, Math.min(90, pitch));

        // Smooth rotation
        float rotSpeed = getSlider("rotationSpeed");
        if (rotSpeed > 0) {
            // Smooth interpolation
            float currentYaw = player.getYaw();
            float currentPitch = player.getPitch();
            float deltaYaw = ((serverYaw - currentYaw) % 360 + 540) % 360 - 180;
            float deltaPitch = serverPitch - currentPitch;
            serverYaw = currentYaw + deltaYaw * rotSpeed;
            serverPitch = currentPitch + deltaPitch * rotSpeed;
        }

        // Silent rotation
        if (getToggle("silent")) {
            try {
                if (client.getNetworkHandler() != null) {
                    client.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(
                        serverYaw, serverPitch, player.isOnGround()));
                }
            } catch (Exception ignored) {}
        } else {
            player.setYaw(serverYaw);
            player.setPitch(serverPitch);
        }

        // Anti-aim randomization
        if (getToggle("antiAim")) {
            serverYaw += (Math.random() - 0.5) * 0.5f;
            serverPitch += (Math.random() - 0.5) * 0.2f;
        }

        // Force crit
        if (getToggle("forceCrit")) {
            forceCriticalHit();
        }

        // Attack
        if (getToggle("swing")) {
            player.swingHand(Hand.MAIN_HAND);
        }

        // Attack with interaction manager
        try {
            client.interactionManager.attackEntity(player, target);
        } catch (Exception e) {
            VoidClientMod.LOGGER.error("KillAura attack failed", e);
        }

        // Backtrack hit
        if (getToggle("backtrack")) {
            performBacktrackHit(target);
        }

        lastAttackTime = System.currentTimeMillis();
    }

    private boolean isValidTarget(LivingEntity target) {
        if (target == null || !target.isAlive()) return false;
        double range = getNumber("range");
        if (player.squaredDistanceTo(target) > range * range * 1.5) return false;

        if (getToggle("wallCheck") && !hasLOS(target)) {
            // Check through walls
            if (getToggle("throughWalls")) {
                if (!canHitThroughWalls(target)) return false;
            } else {
                return false;
            }
        }
        return true;
    }

    private void findTargets() {
        int range = getNumber("range");
        int fov = getNumber("fov");
        var list = client.world.getEntitiesByClass(LivingEntity.class, 
            player.getBoundingBox().expand(range), 
            e -> e != player && e.isAlive() && e.getHealth() > 0 && !e.isInvisible());

        Vec3d look = player.getRotationVec(1f);
        Vec3d eyes = player.getEyePos();

        for (LivingEntity e : list) {
            double dist = player.squaredDistanceTo(e);
            if (dist > getNumber("range") * getNumber("range")) continue;

            Vec3d to = e.getPos().add(0, e.getStandingEyeHeight() * 0.5, 0).subtract(eyes).normalize();
            double angle = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, look.dotProduct(to)))));
            if (fov < 360 && angle > fov) continue;

            if (getToggle("throughWalls")) {
                if (canHitThroughWalls(e)) {
                    targets.add(e);
                }
            } else {
                targets.add(e);
            }
        }
    }

    private boolean canHitThroughWalls(LivingEntity target) {
        if (!getToggle("throughWalls")) return false;
        
        Vec3d eyes = player.getEyePos();
        Vec3d targetPos = target.getPos().add(0, target.getStandingEyeHeight() * 0.5, 0);
        var ctx = new RaycastContext(eyes, targetPos, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, player);
        HitResult res = client.world.raycast(ctx);
        
        if (res != null && res.getType() == HitResult.Type.BLOCK) {
            double distToBlock = eyes.distanceTo(res.getPos());
            double distToTarget = eyes.distanceTo(targetPos);
            return distToBlock + 1.0 >= distToTarget;
        }
        return true;
    }

    private void sortTargets() {
        String priority = getDropdown("targetPriority");
        switch (priority) {
            case "Distance" -> targets.sort(Comparator.comparingDouble(e -> player.squaredDistanceTo(e)));
            case "Health" -> targets.sort(Comparator.comparingDouble(LivingEntity::getHealth));
            case "Threat" -> targets.sort((a, b) -> {
                boolean aHostile = a instanceof net.minecraft.entity.mob.Monster;
                boolean bHostile = b instanceof net.minecraft.entity.mob.Monster;
                if (aHostile != bHostile) return aHostile ? -1 : 1;
                return Double.compare(player.squaredDistanceTo(a), player.squaredDistanceTo(b));
            });
            case "Angle" -> {
                Vec3d look = player.getRotationVec(1f);
                Vec3d eyes = player.getEyePos();
                targets.sort((a, b) -> {
                    Vec3d toA = a.getPos().add(0, a.getStandingEyeHeight() * 0.5, 0).subtract(eyes).normalize();
                    Vec3d toB = b.getPos().add(0, b.getStandingEyeHeight() * 0.5, 0).subtract(eyes).normalize();
                    double angleA = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, look.dotProduct(toA)))));
                    double angleB = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, look.dotProduct(toB)))));
                    return Double.compare(angleA, angleB);
                });
            }
        }
    }

    private boolean hasLOS(LivingEntity target) {
        Vec3d eyes = player.getEyePos();
        Vec3d targetPos = target.getPos().add(0, target.getStandingEyeHeight() * 0.5, 0);
        var hit = client.world.raycast(new RaycastContext(eyes, targetPos, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, player));
        return hit.getType() == HitResult.Type.MISS || hit.getPos().distanceTo(targetPos) < 1;
    }

    private void switchToBestWeapon() {
        var inv = player.getInventory();
        int bestSlot = -1;
        double bestDamage = 0;
        for (int i = 0; i < 9; i++) {
            var stack = inv.getStack(i);
            if (stack.isEmpty()) continue;
            var item = stack.getItem();
            String name = item.toString().toLowerCase();
            double dmg = 0;
            if (name.contains("netherite_sword")) dmg = 8;
            else if (name.contains("diamond_sword")) dmg = 7;
            else if (name.contains("iron_sword")) dmg = 6;
            else if (name.contains("stone_sword")) dmg = 5;
            else if (name.contains("wooden_sword")) dmg = 4;
            else if (name.contains("netherite_axe")) dmg = 10;
            else if (name.contains("diamond_axe")) dmg = 9;
            else if (name.contains("iron_axe")) dmg = 8;
            else if (name.contains("stone_axe")) dmg = 7;
            else if (name.contains("wooden_axe")) dmg = 6;
            else if (name.contains("trident")) dmg = 8;
            else if (name.contains("mace")) dmg = 12;
            if (dmg > bestDamage) {
                bestDamage = dmg;
                bestSlot = i;
            }
        }
        if (bestSlot != -1 && bestSlot != player.getInventory().selectedSlot) {
            player.getInventory().selectedSlot = bestSlot;
        }
    }

    private void forceCriticalHit() {
        if (player.isOnGround()) {
            if (client.getNetworkHandler() != null) {
                client.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(
                    player.getX(), player.getY(), player.getZ(), false));
            }
            // Also set fall distance
            try {
                var field = net.minecraft.entity.LivingEntity.class.getDeclaredField("fallDistance");
                field.setAccessible(true);
                field.setFloat(player, 0.5f);
            } catch (Exception ignored) {}
        }
    }

    private void storeBacktrackPositions() {
        for (LivingEntity entity : client.world.getEntitiesByClass(LivingEntity.class, 
                player.getBoundingBox().expand(getNumber("range")), e -> e != player && e.isAlive())) {
            Vec3d[] positions = backtrackPositions.getOrDefault(entity, new Vec3d[getNumber("backtrackTicks")]);
            // Shift array
            System.arraycopy(positions, 1, positions, 0, positions.length - 1);
            positions[positions.length - 1] = entity.getPos();
            backtrackPositions.put(entity, positions);
        }
    }

    private void performBacktrackHit(LivingEntity target) {
        Vec3d[] positions = backtrackPositions.get(target);
        if (positions == null || positions[0] == null) return;
        
        // Try to hit at previous position
        for (int i = 0; i < positions.length; i++) {
            Vec3d pos = positions[i];
            if (pos == null) continue;
            
            Vec3d targetPos = pos.add(0, target.getStandingEyeHeight() * 0.5, 0);
            Vec3d eyePos = player.getEyePos();
            double dx = targetPos.x - eyePos.x;
            double dy = targetPos.y - eyePos.y;
            double dz = targetPos.z - eyePos.z;
            double horiz = Math.sqrt(dx * dx + dz * dz);
            double yaw = Math.toDegrees(Math.atan2(dz, dx)) - 90;
            double pitch = -Math.toDegrees(Math.atan2(dy, horiz));
            
            try {
                if (client.getNetworkHandler() != null) {
                    client.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(
                        (float) yaw, (float) Math.max(-90, Math.min(90, pitch)), player.isOnGround()));
                    client.interactionManager.attackEntity(player, target);
                    break; // Only try one backtrack position per attack
                }
            } catch (Exception ignored) {}
        }
    }

    private Vec3d getTargetHitPos(LivingEntity target) {
        if (getToggle("hitbox")) {
            // Aim at center of expanded hitbox
            return target.getPos().add(0, target.getStandingEyeHeight() * 0.5, 0);
        }
        
        // Predict movement
        if (getToggle("predictMovement")) {
            Vec3d vel = target.getVelocity();
            return target.getPos().add(vel.x * 0.5, target.getStandingEyeHeight() * 0.5 + vel.y * 0.1, vel.z * 0.5);
        }
        
        return target.getPos().add(0, target.getStandingEyeHeight() * 0.85, 0);
    }

    private void switchToBestWeapon() {
        var inv = player.getInventory();
        int bestSlot = -1;
        double bestDamage = 0;
        for (int i = 0; i < 9; i++) {
            var stack = inv.getStack(i);
            if (stack.isEmpty()) continue;
            var item = stack.getItem();
            String name = item.toString().toLowerCase();
            double dmg = 0;
            if (name.contains("netherite_sword")) dmg = 8;
            else if (name.contains("diamond_sword")) dmg = 7;
            else if (name.contains("iron_sword")) dmg = 6;
            else if (name.contains("stone_sword")) dmg = 5;
            else if (name.contains("wooden_sword")) dmg = 4;
            else if (name.contains("netherite_axe")) dmg = 10;
            else if (name.contains("diamond_axe")) dmg = 9;
            else if (name.contains("iron_axe")) dmg = 8;
            else if (name.contains("stone_axe")) dmg = 7;
            else if (name.contains("wooden_axe")) dmg = 6;
            else if (name.contains("trident")) dmg = 8;
            else if (name.contains("mace")) dmg = 12;
            if (dmg > bestDamage) {
                bestDamage = dmg;
                bestSlot = i;
            }
        }
        if (bestSlot != -1 && bestSlot != player.getInventory().selectedSlot) {
            player.getInventory().selectedSlot = bestSlot;
        }
    }

    public int getAttackCooldown() { return attackCooldown; }
    public void setAttackCooldown(int ticks) { this.attackCooldown = ticks; }
    public List<LivingEntity> getTargets() { return new ArrayList<>(targets); }
    public LivingEntity getCurrentTarget() { return currentTarget; }
}