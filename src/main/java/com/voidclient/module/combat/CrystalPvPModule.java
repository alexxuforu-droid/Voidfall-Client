package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.core.PlayerController;
import com.voidclient.core.TaskScheduler;
import com.voidclient.core.WorldScanner;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Crystal PvP Bot (Phase 2.1): Advanced crystal PvP automation.
 * - Auto-place crystals on optimal positions
 * - Auto-explode crystals (attack)
 * - Auto-eat gapples/food
 * - Auto-totem swap
 * - Configurable aggression levels
 */
public class CrystalPvPModule extends Module {

    private final PlayerController controller = PlayerController.getInstance();
    private final InventoryManager inventory = InventoryManager.getInstance();
    private final WorldScanner scanner = WorldScanner.getInstance();
    
    private int placeCooldown = 0;
    private int attackCooldown = 0;
    private int eatCooldown = 0;
    private int totemCooldown = 0;
    private int scanCooldown = 0;
    
    private List<BlockPos> crystalPositions = new ArrayList<>();
    private BlockPos lastPlacePos = null;
    private EndCrystalEntity targetCrystal = null;

    public CrystalPvPModule() {
        super("Crystal PvP", "Advanced crystal PvP automation (place, explode, eat, totem)", ModuleCategory.COMBAT);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("aggression", "Aggression", "Combat style",
            new String[]{"Passive", "Balanced", "Aggressive", "Suicidal"}, 1));
        addSetting(ModuleSetting.toggle("autoPlace", "Auto Place", "Place crystals on targets", true));
        addSetting(ModuleSetting.toggle("autoExplode", "Auto Explode", "Break crystals to damage targets", true));
        addSetting(ModuleSetting.toggle("autoEat", "Auto Eat", "Eat gapples/food when low", true));
        addSetting(ModuleSetting.toggle("autoTotem", "Auto Totem", "Swap to totem when low health", true));
        addSetting(ModuleSetting.toggle("antiSuffocate", "Anti-Suffocate", "Avoid placing crystals that suffocate self", true));
        addSetting(ModuleSetting.number("placeRange", "Place Range", "Max distance to place crystals", 3, 6, 5));
        addSetting(ModuleSetting.number("attackRange", "Attack Range", "Max distance to attack crystals", 3, 6, 5));
        addSetting(ModuleSetting.number("eatHealth", "Eat At Health", "Health threshold to eat (half-hearts)", 4, 18, 10));
        addSetting(ModuleSetting.number("totemHealth", "Totem At Health", "Health threshold for totem (half-hearts)", 2, 10, 4));
        addSetting(ModuleSetting.number("placeDelay", "Place Delay", "Ticks between placements", 1, 10, 4));
        addSetting(ModuleSetting.number("attackDelay", "Attack Delay", "Ticks between attacks", 1, 10, 4));
    }

    @Override
    protected void registerDependencies() {
        addDependency(com.voidclient.module.ModuleDependency.item(Items.END_CRYSTAL, "Requires End Crystals"));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Crystal PvP enabled");
        placeCooldown = 0;
        attackCooldown = 0;
        eatCooldown = 0;
        totemCooldown = 0;
        scanCooldown = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Crystal PvP disabled");
    }

    @Override
    public void onTick() {
        if (player == null) return;
        
        // Auto-eat
        if (getToggle("autoEat") && eatCooldown <= 0) {
            handleAutoEat();
        }
        
        // Auto-totem
        if (getToggle("autoTotem") && totemCooldown <= 0) {
            handleAutoTotem();
        }
        
        // Find targets
        if (scanCooldown <= 0) {
            updateTargets();
            scanCooldown = 5;
        } else {
            scanCooldown--;
        }
        
        // Auto-place crystals
        if (getToggle("autoPlace") && placeCooldown <= 0) {
            handlePlaceCrystals();
        }
        
        // Auto-explode crystals
        if (getToggle("autoExplode") && attackCooldown <= 0) {
            handleExplodeCrystals();
        }
        
        // Decrement cooldowns
        if (placeCooldown > 0) placeCooldown--;
        if (attackCooldown > 0) attackCooldown--;
        if (eatCooldown > 0) eatCooldown--;
        if (totemCooldown > 0) totemCooldown--;
    }

    private void updateTargets() {
        crystalPositions.clear();
        
        if (player.getWorld() == null) return;
        
        // Find all end crystals in range
        int range = getNumber("placeRange");
        Box box = new Box(
            player.getX() - range, player.getY() - range, player.getZ() - range,
            player.getX() + range, player.getY() + range, player.getZ() + range
        );
        
        List<EndCrystalEntity> crystals = player.getWorld().getEntitiesByClass(
            EndCrystalEntity.class, box, Entity::isAlive);
        
        // Find valid crystal placement positions around targets
        List<PlayerEntity> targets = scanner.findPlayers(player.getBlockPos(), range);
        
        for (PlayerEntity target : targets) {
            if (target == player) continue;
            if (!isValidTarget(target)) continue;
            
            // Find crystal positions around target
            List<BlockPos> positions = findCrystalPositions(target.getBlockPos());
            crystalPositions.addAll(positions);
        }
    }

    private boolean isValidTarget(PlayerEntity target) {
        double dist = player.squaredDistanceTo(target);
        int maxRange = getNumber("placeRange") * getNumber("placeRange");
        return dist <= maxRange && target.isAlive() && !target.isSpectator();
    }

    private List<BlockPos> findCrystalPositions(BlockPos targetPos) {
        List<BlockPos> positions = new ArrayList<>();
        int range = 1; // Adjacent to target
        
        for (int x = -range; x <= range; x++) {
            for (int z = -range; z <= range; z++) {
                if (x == 0 && z == 0) continue;
                
                BlockPos base = targetPos.add(x, 0, z);
                BlockPos placePos = base.up(); // Place on top of block
                
                if (isValidCrystalPosition(placePos, targetPos)) {
                    positions.add(placePos);
                }
            }
        }
        
        // Sort by damage potential (closest to target center)
        positions.sort(Comparator.comparingDouble(p -> p.getSquaredDistance(targetPos)));
        return positions;
    }

    private boolean isValidCrystalPosition(BlockPos pos, BlockPos targetPos) {
        if (player.getWorld() == null) return false;
        
        BlockPos base = pos.down();
        // Must be bedrock or obsidian
        var baseState = player.getWorld().getBlockState(base);
        if (!baseState.isOf(Blocks.BEDROCK) && !baseState.isOf(Blocks.OBSIDIAN)) return false;
        
        // Position must be air
        var posState = player.getWorld().getBlockState(pos);
        if (!posState.isAir()) return false;
        
        // Position above must be air (for crystal)
        var aboveState = player.getWorld().getBlockState(pos.up());
        if (!aboveState.isAir()) return false;
        
        // Anti-suffocate check
        if (getToggle("antiSuffocate")) {
            if (pos.getSquaredDistance(player.getBlockPos()) <= 4) {
                // Too close to self
                return false;
            }
        }
        
        // Can we actually place there? (raycast)
        Vec3d eyes = player.getEyePos();
        Vec3d target = Vec3d.ofCenter(pos).add(0, 0.5, 0);
        var hit = player.getWorld().raycast(new RaycastContext(
            eyes, target, RaycastContext.ShapeType.OUTLINE, 
            RaycastContext.FluidHandling.NONE, player));
        return hit.getType() == net.minecraft.util.hit.HitResult.Type.BLOCK;
    }

    private void handlePlaceCrystals() {
        if (!inventory.hasItem(Items.END_CRYSTAL)) return;
        if (crystalPositions.isEmpty()) return;
        
        // Find best position
        BlockPos bestPos = null;
        double bestScore = -1;
        
        for (BlockPos pos : crystalPositions) {
            double score = scoreCrystalPosition(pos);
            if (score > bestScore) {
                bestScore = score;
                bestPos = pos;
            }
        }
        
        if (bestPos == null) return;
        
        // Place crystal
        inventory.swapToItem(Items.END_CRYSTAL);
        if (controller.placeBlock(bestPos, Direction.UP)) {
            placeCooldown = getNumber("placeDelay");
            lastPlacePos = bestPos;
            VoidClientMod.LOGGER.debug("Placed crystal at " + bestPos);
        }
    }

    private double scoreCrystalPosition(BlockPos pos) {
        // Prefer positions that hit multiple targets
        double score = 0;
        List<PlayerEntity> targets = scanner.findPlayers(player.getBlockPos(), getNumber("placeRange"));
        
        for (PlayerEntity target : targets) {
            if (!isValidTarget(target)) continue;
            double dist = pos.getSquaredDistance(target.getBlockPos());
            if (dist <= 16) { // 4 blocks explosion radius
                score += 100 / (dist + 1);
            }
        }
        
        // Penalize self-damage
        double selfDist = pos.getSquaredDistance(player.getBlockPos());
        if (selfDist <= 9) score -= 50;
        
        return score;
    }

    private void handleExplodeCrystals() {
        // Find crystals to attack
        int range = getNumber("attackRange");
        Box box = new Box(
            player.getX() - range, player.getY() - range, player.getZ() - range,
            player.getX() + range, player.getY() + range, player.getZ() + range
        );
        
        List<EndCrystalEntity> crystals = player.getWorld().getEntitiesByClass(
            EndCrystalEntity.class, box, Entity::isAlive);
        
        if (crystals.isEmpty()) return;
        
        // Find best crystal to attack (one that hits most enemies)
        EndCrystalEntity best = null;
        int bestHits = 0;
        
        for (EndCrystalEntity crystal : crystals) {
            int hits = countPotentialHits(crystal);
            if (hits > bestHits) {
                bestHits = hits;
                best = crystal;
            }
        }
        
        if (best != null && bestHits > 0) {
            // Attack crystal
            controller.attackEntity(best);
            attackCooldown = getNumber("attackDelay");
            VoidClientMod.LOGGER.debug("Attacked crystal for " + bestHits + " potential hits");
        }
    }

    private int countPotentialHits(EndCrystalEntity crystal) {
        int hits = 0;
        List<PlayerEntity> targets = scanner.findPlayers(player.getBlockPos(), getNumber("attackRange"));
        
        for (PlayerEntity target : targets) {
            if (target == player) continue;
            if (crystal.squaredDistanceTo(target) <= 16) { // 4 block radius
                hits++;
            }
        }
        
        // Penalize if it would hit us
        if (crystal.squaredDistanceTo(player) <= 9) hits -= 2;
        
        return Math.max(0, hits);
    }

    private void handleAutoEat() {
        float health = player.getHealth();
        float maxHealth = player.getMaxHealth();
        int eatThreshold = getNumber("eatHealth"); // half-hearts
        
        if (health <= eatThreshold) {
            if (inventory.hasItem(Items.ENCHANTED_GOLDEN_APPLE)) {
                inventory.swapToItem(Items.ENCHANTED_GOLDEN_APPLE);
            } else if (inventory.hasItem(Items.GOLDEN_APPLE)) {
                inventory.swapToItem(Items.GOLDEN_APPLE);
            } else if (inventory.hasFood()) {
                inventory.swapToFood();
            } else {
                return; // No food
            }
            
            // Use item
            var im = MinecraftClient.getInstance().interactionManager;
            if (im != null) {
                im.interactItem(player, Hand.MAIN_HAND);
                eatCooldown = 20; // 1 second cooldown
            }
        }
    }

    private void handleAutoTotem() {
        float health = player.getHealth();
        int totemThreshold = getNumber("totemHealth");
        
        if (health <= totemThreshold) {
            if (inventory.hasItem(Items.TOTEM_OF_UNDYING)) {
                // Check offhand
                ItemStack offhand = player.getOffHandStack();
                if (offhand.getItem() != Items.TOTEM_OF_UNDYING) {
                    // Find totem in inventory
                    int totemSlot = -1;
                    var inv = player.getInventory();
                    for (int i = 0; i < inv.size(); i++) {
                        if (inv.getStack(i).getItem() == Items.TOTEM_OF_UNDYING) {
                            totemSlot = i;
                            break;
                        }
                    }
                    if (totemSlot >= 0) {
                        ItemStack totem = inv.getStack(totemSlot);
                        ItemStack off = inv.getStack(inv.size() - 1); // offhand slot
                        inv.setStack(inv.size() - 1, totem);
                        inv.setStack(totemSlot, off);
                    }
                    totemCooldown = 60; // 3 seconds
                    VoidClientMod.LOGGER.info("Swapped to totem!");
                }
            }
        }
    }
}