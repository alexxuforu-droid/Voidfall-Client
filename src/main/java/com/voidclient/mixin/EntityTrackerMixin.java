package com.voidclient.mixin;

import com.voidclient.feature.bestiary.Bestiary;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.registry.RegistryKey;
import net.minecraft.world.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashSet;
import java.util.Set;

/**
 * BLACK_MILK Feature 2 (BESTIARY) — encounter + kill tracking.
 *
 * <p>Read-only, client-side only. The encounter hook fires on an entity's
 * first CLIENT tick (per-entity session gate via {@link #seen} — one
 * increment per distinct spawn, not per tick), the kill hook on the
 * client-side death path. Everything is try/caught: the bestiary must
 * never disturb the game (the plan's tolerance rule).</p>
 */
@Mixin(Entity.class)
public abstract class EntityTrackerMixin {

    @Shadow
    public abstract net.minecraft.util.math.BlockPos getBlockPos();

    /** Entities already recorded this session — the once-per-spawn gate. */
    private static final Set<Integer> seen = new HashSet<>();

    @Inject(method = "tick", at = @At("HEAD"))
    private void voidfall$onEntityTick(CallbackInfo ci) {
        try {
            Entity self = (Entity)(Object)this;
            // Client world only, and never the local player.
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc == null || mc.player == null || mc.world == null) return;
            if (self == mc.player || self.getWorld() != mc.world) return;
            if (!(self instanceof LivingEntity) || self instanceof net.minecraft.entity.player.PlayerEntity) {
                return; // mobs only — players are privacy-sensitive
            }
            int id = self.getId();
            if (seen.contains(id)) return; // already recorded this session
            seen.add(id);
            if (seen.size() > 4096) seen.clear(); // long-session safety

            String biome = "unknown";
            try {
                var key = mc.world.getBiome(self.getBlockPos()).getKey();
                if (key.isPresent()) {
                    biome = key.map(RegistryKey<Biome>::getValue)
                        .map(Object::toString).orElse("unknown");
                }
            } catch (Exception ignored) {}

            Bestiary.recordEncounter(
                self.getClass().getSimpleName(),
                self.getName().getString(),
                self.getX(), self.getY(), self.getZ(),
                biome);
        } catch (Throwable ignored) {
            // Read-only feature: any failure skips the record silently.
        }
    }

    @Inject(method = "onRemoved", at = @At("HEAD"))
    private void voidfall$onRemoved(CallbackInfo ci) {
        try {
            Entity self = (Entity)(Object)this;
            if (self instanceof LivingEntity living && living.isDead()) {
                int id = self.getId();
                if (seen.contains(id)) {
                    Bestiary.recordKill(self.getClass().getSimpleName());
                }
            }
        } catch (Throwable ignored) {}
    }
}