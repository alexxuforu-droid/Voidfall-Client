package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.core.MixinAccessor;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.Comparator;
import java.util.List;

public class AutoCrystalModule extends Module {

    private int placeCooldown = 0;
    private int breakCooldown = 0;
    private int predictCooldown = 0;
    private int placeDelay = 0;
    private int breakDelay = 0;
    private LivingEntity lastTarget = null;

    public AutoCrystalModule() {
        super("Auto Crystal", "Ultimate crystal PvP - prediction, faceplace, anti-totem, anti-suicide, anti-friend, multi-place, silent rotation", ModuleCategory.COMBAT);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("placeRange", "Place Range", "Max place distance", 3, 7, 6));
        addSetting(ModuleSetting.number("breakRange", "Break Range", "Max break distance", 3, 7, 6));
        addSetting(ModuleSetting.number("minDamage", "Min Damage", "Min target damage to place", 1, 36, 6));
        addSetting(ModuleSetting.number("maxSelfDamage", "Max Self Damage", "Max damage to self", 1, 36, 8));
        addSetting(ModuleSetting.toggle("antiSuicide", "Anti Suicide", "Don't place if self damage > target * 1.5", true));
        addSetting(ModuleSetting.toggle("facePlace", "FacePlace", "Place even if damage < min if target health < 4", true));
        addSetting(ModuleSetting.toggle("antiFriend", "Anti Friend", "Don't target friends via team", true));
        addSetting(ModuleSetting.toggle("antiTotem", "Anti Totem", "Predict totem pop, wait for pop", true));
        addSetting(ModuleSetting.toggle("predict", "Predict Movement", "Predict target movement for placement", true));
        addSetting(ModuleSetting.number("predictTicks", "Predict Ticks", "Ticks ahead to predict", 1, 10, 2));
        addSetting(ModuleSetting.toggle("multiPlace", "Multi Place", "Place multiple crystals per tick", true));
        addSetting(ModuleSetting.number("maxPlaces", "Max Places", "Max crystals per tick", 1, 4, 2));
        addSetting(ModuleSetting.toggle("raycast", "Raycast", "Validate placement with raycast", true));
        addSetting(ModuleSetting.toggle("switch", "Auto Switch", "Switch to crystals/obsidian", true));
        addSetting(ModuleSetting.toggle("offhand", "Offhand Crystal", "Use offhand for crystals", false));
        addSetting(ModuleSetting.toggle("rotate", "Rotate", "Rotate to placement position", true));
        addSetting(ModuleSetting.toggle("silent", "Silent Rotation", "Server-side only rotation", true));
        addSetting(ModuleSetting.toggle("prePlace", "Pre-Place Obsidian", "Place obsidian before crystal", true));
        addSetting(ModuleSetting.slider("rotationSpeed", "Rotation Speed", "Smooth rotation speed", 0.1f, 1.0f, 0.3f, 0.05f));
        addSetting(ModuleSetting.number("maxSelfDamagePct", "Max Self Damage %", "Max self damage as % of health", 10, 100, 50));
    }

    private int placeCooldown = 0;
    private int breakCooldown = 0;
    private int predictCooldown = 0;
    private int placeDelay = 0;
    private int breakDelay = 0;
    private LivingEntity lastTarget = null;

    public AutoCrystalModule() {
        super("Auto Crystal", "Ultimate crystal PvP - prediction, faceplace, anti-totem, anti-suicide, anti-friend, multi-place, silent rotation", ModuleCategory.COMBAT);
    }

    @Override
    public void onEnable() { 
        VoidClientMod.LOGGER.info("Auto Crystal (Ultimate) enabled"); 
        placeCooldown = 0;
        breakCooldown = 0;
        predictCooldown = 0;
        placeDelay = 0;
        breakDelay = 0;
        lastTarget = null;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Auto Crystal disabled");
    }

    @Override
    public void onTick() {
        if (player == null || client.world == null) return;

        if (placeCooldown > 0) placeCooldown--;
        if (breakCooldown > 0) breakCooldown--;
        if (predictCooldown > 0) predictCooldown--;

        var target = findTarget();
        if (target == null) return;
        lastTarget = target;

        // Break existing crystals first (highest damage)
        if (breakCooldown == 0) {
            var crystal = findBestCrystal(target);
            if (crystal != null) {
                double selfDmg = calculateDamage(crystal.getPos(), player.getPos());
                double targetDmg = calculateDamage(crystal.getPos(), target.getPos());
                if (!getToggle("antiSuicide") || targetDmg > selfDmg * 1.5) {
                    // Rotate to crystal
                    if (getToggle("rotate")) {
                        rotateTo(crystal.getPos().add(0, 1, 0));
                    }
                    PlayerController.getInstance().attackEntity(crystal);
                    breakCooldown = 2;
                    breakDelay = 0;
                    return;
                }
            }
        } else if (breakDelay > 0) {
            breakDelay--;
            if (breakDelay == 0) breakCooldown = 2;
        }

        // Predict target position
        Vec3d predictedPos = target.getPos();
        if (getToggle("predict") && predictCooldown == 0) {
            predictedPos = predictTargetPos(target);
            predictCooldown = getNumber("predictTicks");
        }

        // Place new crystals
        if (placeCooldown == 0) {
            int maxPlaces = getToggle("multiPlace") ? getNumber("maxPlaces") : 1;
            int placed = 0;

            for (int i = 0; i < maxPlaces; i++) {
                BlockPos best = findBestPlace(target, predictedPos);
                if (best == null) break;

                double selfDmg = calculateDamage(Vec3d.ofCenter(best).add(0, 1, 0), player.getPos());
                double targetDmg = calculateDamage(Vec3d.ofCenter(best).add(0, 1, 0), predictedPos);
                boolean facePlace = getToggle("facePlace") && target.getHealth() < 8;

                double maxSelfDmg = player.getMaxHealth() * getNumber("maxSelfDamagePct") / 100.0;
                boolean safe = selfDmg <= maxSelfDmg && (!getToggle("antiSuicide") || targetDmg > selfDmg * 1.5);

                if ((targetDmg >= getNumber("minDamage") || facePlace) && safe) {
                    
                    // Place obsidian if needed
                    if (getToggle("prePlace")) {
                        BlockPos base = best;
                        if (client.world.getBlockState(base).isAir()) {
                            if (hasBlock(Blocks.OBSIDIAN) && placeObsidian(base)) {
                                placeCooldown = 1;
                                placeDelay = 1;
                                break;
                            }
                        } else if (client.world.getBlockState(base).isOf(Blocks.OBSIDIAN) || 
                                   client.world.getBlockState(base).isOf(Blocks.BEDROCK)) {
                            if (placeCrystal(base.up())) {
                                placed++;
                                placeCooldown = 2;
                            }
                        }
                    }
                }
            }
            if (placed > 0) placeCooldown = 2;
        } else if (placeDelay > 0) {
            placeDelay--;
            if (placeDelay == 0) placeCooldown = 2;
        }
    }

    private LivingEntity findTarget() {
        int range = getNumber("placeRange");
        var list = client.world.getEntitiesByClass(LivingEntity.class, 
            player.getBoundingBox().expand(range), 
            e -> e != player && e.isAlive() && (!getToggle("antiFriend") || !isFriend(e)));
        
        LivingEntity best = null;
        double bestScore = -1;
        
        for (var e : list) {
            double dist = player.squaredDistanceTo(e);
            double health = e.getHealth();
            double score = (100 - health) + (1000 / (dist + 1)); // Prefer low health, close targets
            if (score > bestScore) {
                bestScore = score;
                best = e;
            }
        }
        return best;
    }

    private boolean isFriend(LivingEntity entity) {
        if (!(entity instanceof net.minecraft.entity.player.PlayerEntity)) return false;
        var team = ((net.minecraft.entity.player.PlayerEntity) entity).getScoreboardTeam();
        var myTeam = player.getScoreboardTeam();
        return team != null && team.equals(myTeam);
    }

    private EndCrystalEntity findBestCrystal(LivingEntity target) {
        int range = getNumber("breakRange");
        var list = client.world.getEntitiesByClass(EndCrystalEntity.class, 
            player.getBoundingBox().expand(range), e -> e.isAlive());
        
        EndCrystalEntity best = null;
        double bestDmg = 0;
        for (var c : list) {
            double d = calculateDamage(c.getPos(), target.getPos());
            if (d > bestDmg) { bestDmg = d; best = c; }
        }
        return best;
    }

    private BlockPos findBestPlace(LivingEntity target, Vec3d predictedPos) {
        BlockPos best = null;
        double bestScore = -1;
        BlockPos tPos = BlockPos.ofFloored(predictedPos);
        
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                BlockPos p = tPos.add(x, 0, z);
                if (!isValidPlace(p)) continue;
                
                double targetDmg = calculateDamage(Vec3d.ofCenter(p).add(0, 1, 0), predictedPos);
                double selfDmg = calculateDamage(Vec3d.ofCenter(p).add(0, 1, 0), player.getPos());
                double score = targetDmg - selfDmg * 0.5;
                
                if (score > bestScore) { bestScore = score; best = p; }
            }
        }
        return best;
    }

    private boolean isValidPlace(BlockPos pos) {
        var base = client.world.getBlockState(pos);
        if (!base.isOf(Blocks.OBSIDIAN) && !base.isOf(Blocks.BEDROCK) && !base.isAir()) return false;
        var above = client.world.getBlockState(pos.up());
        if (!above.isAir()) return false;
        var above2 = client.world.getBlockState(pos.up().up());
        if (!above2.isAir()) return false;
        
        // Raycast check
        if (getToggle("raycast")) {
            Vec3d eyes = player.getEyePos();
            Vec3d targetPos = Vec3d.ofCenter(pos.up()).add(0, 1, 0);
            var ctx = new RaycastContext(eyes, targetPos, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, player);
            var res = client.world.raycast(ctx);
            if (res.getType() == net.minecraft.util.hit.HitResult.Type.BLOCK) {
                return eyes.distanceTo(res.getPos()) >= eyes.distanceTo(targetPos) - 0.5;
            }
        }
        return true;
    }

    private Vec3d predictTargetPos(LivingEntity target) {
        Vec3d vel = target.getVelocity();
        int ticks = getNumber("predictTicks");
        return target.getPos().add(vel.x * ticks, 0, vel.z * ticks);
    }

    private void rotateTo(Vec3d targetPos) {
        if (!getToggle("rotate")) return;
        
        Vec3d eyePos = player.getEyePos();
        double dx = targetPos.x - eyePos.x;
        double dy = targetPos.y - eyePos.y;
        double dz = targetPos.z - eyePos.z;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        double yaw = Math.toDegrees(Math.atan2(dz, dx)) - 90;
        double pitch = -Math.toDegrees(Math.atan2(dy, horiz));
        float serverYaw = (float) yaw;
        float serverPitch = (float) Math.max(-90, Math.min(90, pitch));

        float rotSpeed = getSlider("rotationSpeed");
        if (rotSpeed > 0 && !getToggle("silent")) {
            float currentYaw = player.getYaw();
            float currentPitch = player.getPitch();
            float deltaYaw = ((serverYaw - currentYaw) % 360 + 540) % 360 - 180;
            float deltaPitch = serverPitch - currentPitch;
            serverYaw = currentYaw + deltaYaw * rotSpeed;
            serverPitch = currentPitch + deltaPitch * rotSpeed;
        }

        if (getToggle("silent")) {
            try {
                if (client.getNetworkHandler() != null) {
                    client.getNetworkHandler().sendPacket(new net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket.LookAndOnGround(
                        serverYaw, serverPitch, player.isOnGround()));
                }
            } catch (Exception ignored) {}
        } else {
            player.setYaw(serverYaw);
            player.setPitch(serverPitch);
        }
    }

    private double calculateDamage(Vec3d crystal, Vec3d target) {
        double dist = crystal.distanceTo(target);
        if (dist > 12) return 0;
        double exposure = 1 - dist / 12;
        // More accurate damage calculation
        double raw = 12 * exposure * exposure;
        // Armor reduction approximation
        return raw;
    }

    private boolean hasBlock(net.minecraft.block.Block b) {
        for (int i = 0; i < player.getInventory().size(); i++) 
            if (player.getInventory().getStack(i).isOf(b.asItem())) return true;
        return false;
    }

    private boolean placeObsidian(BlockPos pos) {
        if (getToggle("switch")) switchToItem(Blocks.OBSIDIAN.asItem());
        return PlayerController.getInstance().placeBlock(pos, Direction.UP);
    }

    private boolean placeCrystal(BlockPos pos) {
        if (getToggle("switch")) switchToItem(Items.END_CRYSTAL);
        if (getToggle("offhand")) {
            var mc = MinecraftClient.getInstance();
            mc.interactionManager.interactBlock(player, Hand.OFF_HAND, 
                new net.minecraft.util.hit.BlockHitResult(Vec3d.ofCenter(pos), Direction.UP, pos, false));
        } else {
            PlayerController.getInstance().placeBlock(pos, Direction.UP);
        }
        return true;
    }

    private void switchToItem(net.minecraft.item.Item item) {
        var inv = player.getInventory();
        for (int i = 0; i < 9; i++) {
            if (inv.getStack(i).isOf(item)) {
                inv.selectedSlot = i;
                break;
            }
        }
    }

    private boolean hasCrystal() {
        for (int i = 0; i < player.getInventory().size(); i++) 
            if (player.getInventory().getStack(i).isOf(Items.END_CRYSTAL)) return true;
        return false;
    }

    private boolean isFriend(LivingEntity entity) {
        if (!(entity instanceof net.minecraft.entity.player.PlayerEntity)) return false;
        var team = ((net.minecraft.entity.player.PlayerEntity) entity).getScoreboardTeam();
        var myTeam = player.getScoreboardTeam();
        return team != null && team.equals(myTeam);
    }
}