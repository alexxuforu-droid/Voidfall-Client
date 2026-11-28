package com.voidclient.visual;

import com.voidclient.VoidClientMod;
import com.voidclient.core.WorldScanner;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.BarrelBlockEntity;
import net.minecraft.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ESP System (Phase 2.5/5.1): Entity and block highlighting through walls.
 * Features: Player ESP, Chest/Container ESP, Mob ESP, Item ESP, Tracers
 */
public class ESPModule extends Module {

    public static class ESPTarget {
        public final Entity entity;
        public final BlockPos blockPos;
        public final Type type;
        public double distance;
        public long lastSeen;
        
        public ESPTarget(Entity entity, Type type) {
            this.entity = entity;
            this.blockPos = entity.getBlockPos();
            this.type = type;
            this.distance = 0;
            this.lastSeen = System.currentTimeMillis();
        }
        
        public ESPTarget(BlockPos pos, Type type) {
            this.entity = null;
            this.blockPos = pos.toImmutable();
            this.type = type;
            this.distance = 0;
            this.lastSeen = System.currentTimeMillis();
        }
    }
    
    public enum Type {
        PLAYER("Players", 0xFF00FF00),
        HOSTILE_MOB("Hostile Mobs", 0xFFFF0000),
        PASSIVE_MOB("Passive Mobs", 0xFFFFFF00),
        CHEST("Chests", 0xFFFFFF00),
        BARREL("Barrels", 0xFFFFAA00),
        SHULKER("Shulkers", 0xFFFF00FF),
        END_CHEST("Ender Chests", 0xFF00FFFF),
        ITEM("Items", 0xFFFFFFFF),
        XP_ORB("XP Orbs", 0xFF00FF00),
        CRYSTAL("End Crystals", 0xFFFFFFFF),
        SPAWNER("Spawners", 0xFFFF0000);
        
        public final String label;
        public final int color;
        
        Type(String label, int color) {
            this.label = label;
            this.color = color;
        }
    }
    
    private final Map<String, ESPTarget> trackedTargets = new ConcurrentHashMap<>();
    private final WorldScanner scanner = WorldScanner.getInstance();
    private int scanCooldown = 0;
    private int renderCooldown = 0;

    private static ESPModule instance;
    
    public static ESPModule getInstance() {
        if (instance == null) {
            new ESPModule();
        }
        return instance;
    }
    
    public ESPModule() {
        super("ESP", "Entity and container highlighting through walls", ModuleCategory.UTILITY);
        // P1 TRUTH (1.2): the FIRST constructed instance claims the
        // singleton — ModuleManager registers `new ESPModule()` at boot,
        // so the registered module IS the instance ESPRenderer reads.
        // No split state between the registry and the renderer.
        instance = this;
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("players", "Players", "Show player ESP", true));
        addSetting(ModuleSetting.toggle("hostileMobs", "Hostile Mobs", "Show hostile mob ESP", true));
        addSetting(ModuleSetting.toggle("passiveMobs", "Passive Mobs", "Show passive mob ESP", false));
        addSetting(ModuleSetting.toggle("chests", "Chests", "Show chest/barrel/shulker ESP", true));
        addSetting(ModuleSetting.toggle("enderChests", "Ender Chests", "Show ender chest ESP", true));
        addSetting(ModuleSetting.toggle("items", "Dropped Items", "Show item ESP", false));
        addSetting(ModuleSetting.toggle("xpOrbs", "XP Orbs", "Show XP orb ESP", false));
        addSetting(ModuleSetting.toggle("crystals", "End Crystals", "Show end crystal ESP", true));
        addSetting(ModuleSetting.toggle("spawners", "Spawners", "Show mob spawner ESP", true));
        addSetting(ModuleSetting.number("maxDistance", "Max Distance", "Maximum ESP render distance", 10, 100, 50));
        addSetting(ModuleSetting.toggle("tracers", "Tracers", "Draw lines to targets", true));
        addSetting(ModuleSetting.toggle("boxESP", "Box ESP", "Draw 2D boxes around entities", true));
        addSetting(ModuleSetting.toggle("healthBar", "Health Bar", "Show health bar on entities", true));
        addSetting(ModuleSetting.toggle("nameTags", "Name Tags", "Show name/distance tags", true));
        addSetting(ModuleSetting.dropdown("boxMode", "Box Mode", "Box rendering style",
            new String[]{"2D Corners", "2D Full", "3D Wireframe"}, 0));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("ESP enabled");
        trackedTargets.clear();
        scanCooldown = 0;
        // P1 TRUTH (1.2): RenderHooks/GameRendererMixin are driven by real
        // module state — the flags were previously set by nothing, so the
        // mixin's render hook never fired for ESP.
        try {
            com.voidclient.core.RenderHooks.getInstance().setEspEnabled(true);
            com.voidclient.core.RenderHooks.getInstance().setMaxEspDistance(getNumber("maxDistance"));
        } catch (Throwable ignored) {}
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("ESP disabled");
        trackedTargets.clear();
        try {
            com.voidclient.core.RenderHooks.getInstance().setEspEnabled(false);
        } catch (Throwable ignored) {}
    }

    @Override
    public void onTick() {
        if (player == null) return;
        
        if (scanCooldown > 0) { scanCooldown--; return; }
        scanCooldown = 5; // Scan every 5 ticks
        
        updateTargets();
        
        // Clean up old targets
        long now = System.currentTimeMillis();
        trackedTargets.entrySet().removeIf(e -> now - e.getValue().lastSeen > 5000);
    }

    private void updateTargets() {
        if (player.getWorld() == null) return;
        
        int maxDist = getNumber("maxDistance");
        double maxDistSq = maxDist * maxDist;
        
        // Players
        if (getToggle("players")) {
            List<PlayerEntity> players = scanner.findPlayers(player.getBlockPos(), maxDist);
            for (PlayerEntity p : players) {
                if (p == player) continue;
                String key = "player_" + p.getUuid();
                trackedTargets.put(key, new ESPTarget(p, Type.PLAYER));
            }
        }
        
        // Hostile mobs
        if (getToggle("hostileMobs")) {
            List<net.minecraft.entity.mob.MobEntity> mobs = scanner.findHostileMobs(player.getBlockPos(), maxDist);
            for (var m : mobs) {
                String key = "mob_" + m.getId();
                trackedTargets.put(key, new ESPTarget(m, Type.HOSTILE_MOB));
            }
        }
        
        // Passive mobs
        if (getToggle("passiveMobs")) {
            List<net.minecraft.entity.mob.MobEntity> mobs = scanner.findHostileMobs(player.getBlockPos(), maxDist);
            for (var m : mobs) {
                if (!(m instanceof net.minecraft.entity.mob.Monster)) {
                    String key = "mob_" + m.getId();
                    trackedTargets.put(key, new ESPTarget(m, Type.PASSIVE_MOB));
                }
            }
        }
        
        // Containers (chests, barrels, shulkers, ender chests)
        if (getToggle("chests") || getToggle("enderChests")) {
            scanContainers(maxDist);
        }
        
        // End crystals
        if (getToggle("crystals")) {
            scanEndCrystals(maxDist);
        }
        
        // Spawners
        if (getToggle("spawners")) {
            scanSpawners(maxDist);
        }
    }

    private void scanContainers(int radius) {
        if (player.getWorld() == null) return;
        
        BlockPos center = player.getBlockPos();
        int r = radius;
        
        for (int x = -r; x <= r; x++) {
            for (int y = -r; y <= r; y++) {
                for (int z = -r; z <= r; z++) {
                    BlockPos pos = center.add(x, y, z);
                    if (player.squaredDistanceTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5) > r * r) continue;
                    
                    BlockEntity be = player.getWorld().getBlockEntity(pos);
                    if (be == null) continue;
                    
                    Type type = null;
                    if (be instanceof ChestBlockEntity) type = Type.CHEST;
                    else if (be instanceof BarrelBlockEntity) type = Type.BARREL;
                    else if (be instanceof ShulkerBoxBlockEntity) type = Type.SHULKER;
                    else if (be instanceof net.minecraft.block.entity.EnderChestBlockEntity) type = Type.END_CHEST;
                    
                    if (type != null && (type != Type.END_CHEST || getToggle("enderChests"))) {
                        String key = "container_" + pos.asLong();
                        ESPTarget target = trackedTargets.get(key);
                        if (target == null) {
                            trackedTargets.put(key, new ESPTarget(pos, type));
                        } else {
                            target.lastSeen = System.currentTimeMillis();
                        }
                    }
                }
            }
        }
    }

    private void scanEndCrystals(int radius) {
        if (player.getWorld() == null) return;
        Box box = new Box(player.getX() - radius, player.getY() - radius, player.getZ() - radius,
            player.getX() + radius, player.getY() + radius, player.getZ() + radius);
        
        List<net.minecraft.entity.decoration.EndCrystalEntity> crystals = 
            player.getWorld().getEntitiesByClass(net.minecraft.entity.decoration.EndCrystalEntity.class, box, Entity::isAlive);
        
        for (var c : crystals) {
            String key = "crystal_" + c.getId();
            trackedTargets.put(key, new ESPTarget(c, Type.CRYSTAL));
        }
    }

    private void scanSpawners(int radius) {
        if (player.getWorld() == null) return;
        
        BlockPos center = player.getBlockPos();
        int r = radius;
        
        for (int x = -r; x <= r; x++) {
            for (int y = -r; y <= r; y++) {
                for (int z = -r; z <= r; z++) {
                    BlockPos pos = center.add(x, y, z);
                    if (player.squaredDistanceTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5) > r * r) continue;
                    
                    BlockState state = player.getWorld().getBlockState(pos);
                    if (state.isOf(Blocks.SPAWNER)) {
                        String key = "spawner_" + pos.asLong();
                        ESPTarget target = trackedTargets.get(key);
                        if (target == null) {
                            trackedTargets.put(key, new ESPTarget(pos, Type.SPAWNER));
                        } else {
                            target.lastSeen = System.currentTimeMillis();
                        }
                    }
                }
            }
        }
    }

    /** Called from render hook to draw ESP */
    public void render(MatrixStack matrices, VertexConsumerProvider vertexConsumers, Camera camera, float tickDelta) {
        if (!isEnabled()) return;
        if (player == null) return;
        
        Vec3d camPos = camera.getPos();
        
        for (ESPTarget target : trackedTargets.values()) {
            if (!shouldRender(target)) continue;
            
            Vec3d targetPos = target.entity != null 
                ? target.entity.getPos() 
                : Vec3d.ofCenter(target.blockPos);
            
            double dist = camPos.squaredDistanceTo(targetPos);
            int maxDistSq = getNumber("maxDistance") * getNumber("maxDistance");
            if (dist > maxDistSq) continue;
            
            target.distance = Math.sqrt(dist);
            
            // Render box ESP
            if (getToggle("boxESP") && target.entity != null) {
                renderBox(matrices, vertexConsumers, target);
            }
            
            // Render tracers
            if (getToggle("tracers")) {
                renderTracer(matrices, vertexConsumers, camPos, targetPos, target.type.color);
            }
            
            // Render name/health tags
            if (getToggle("nameTags") || getToggle("healthBar")) {
                renderTags(matrices, vertexConsumers, camera, target);
            }
        }
    }

    private boolean shouldRender(ESPTarget target) {
        return switch (target.type) {
            case PLAYER -> getToggle("players");
            case HOSTILE_MOB -> getToggle("hostileMobs");
            case PASSIVE_MOB -> getToggle("passiveMobs");
            case CHEST, BARREL, SHULKER -> getToggle("chests");
            case END_CHEST -> getToggle("enderChests");
            case CRYSTAL -> getToggle("crystals");
            case SPAWNER -> getToggle("spawners");
            default -> false;
        };
    }

    private void renderBox(MatrixStack matrices, VertexConsumerProvider vertexConsumers, ESPTarget target) {
        // Box ESP implementation - simplified for now
        // In a full implementation, this would use the world renderer to draw boxes
    }

    private void renderTracer(MatrixStack matrices, VertexConsumerProvider vertexConsumers, Vec3d from, Vec3d to, int color) {
        // Tracer implementation - simplified
    }

    private void renderTags(MatrixStack matrices, VertexConsumerProvider vertexConsumers, Camera camera, ESPTarget target) {
        // Tag rendering - simplified
    }

    public Collection<ESPTarget> getTargets() {
        return Collections.unmodifiableCollection(trackedTargets.values());
    }
    
    public int getTargetCount() {
        return trackedTargets.size();
    }
}