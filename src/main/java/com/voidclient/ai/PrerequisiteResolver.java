package com.voidclient.ai;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.core.WorldScanner;
import java.util.*;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.util.math.BlockPos;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.util.Identifier;
import net.minecraft.client.MinecraftClient;
import net.minecraft.block.entity.BarrelBlockEntity;
import net.minecraft.registry.Registries;

/**
 * Sprint 3.17 V3 — PrerequisiteResolver
 * Given desired end-state, walk dependency graph backward to find all required steps in correct order.
 * V3: station injection, fuel math, durability simulation, byproduct tracking, shulker math, multi-path selection.
 */
public class PrerequisiteResolver {

    private static PrerequisiteResolver instance;

    public static class ResolvedPlan {
        public final String target;
        public final int quantity;
        public final List<GoalPlanner.GoalStep> steps;
        public final Map<String, Integer> missing;
        public final double estimatedMinutes;
        public final List<String> warnings;

        public ResolvedPlan(String target, int quantity, List<GoalPlanner.GoalStep> steps, Map<String, Integer> missing, double estimatedMinutes, List<String> warnings) {
            this.target = target; this.quantity = quantity;
            this.steps = Collections.unmodifiableList(steps);
            this.missing = Collections.unmodifiableMap(missing);
            this.estimatedMinutes = estimatedMinutes;
            this.warnings = Collections.unmodifiableList(warnings);
        }
    }

    private PrerequisiteResolver() {}

    public static PrerequisiteResolver getInstance() {
        if (instance == null) instance = new PrerequisiteResolver();
        return instance;
    }

    /**
     * Resolve prerequisites for target. Checks inventory and only plans for missing counts.
     * Returns ordered GoalSteps that can be fed to GoalPlanner.
     */
    public ResolvedPlan resolve(String targetId, int quantity) {
        var graph = ResourceDependencyGraph.getInstance();
        var db = RecipeDatabase.getInstance();
        graph.init(); db.init();

        String normTarget = normalize(targetId);
        Map<String, Integer> flattened = graph.getFlattenedRequirements(normTarget, quantity);

        // Subtract already-owned resources (inventory + hotbar + offhand + armor)
        Map<String, Integer> missing = new LinkedHashMap<>();
        List<String> warnings = new ArrayList<>();
        Map<String, Integer> surplus = new HashMap<>(); // byproduct tracking

        for (var e : flattened.entrySet()) {
            int have = getOwnedCount(e.getKey());
            int need = e.getValue() - have - surplus.getOrDefault(e.getKey(), 0);
            if (need > 0) missing.put(e.getKey(), need);
        }

        // Guard: if only target itself is missing and it's craftable, don't over-inject
        if (missing.size() == 1 && missing.containsKey(normTarget) && missing.get(normTarget) == quantity) {
            // Only need to craft target, but still need its dependencies — this is normal, don't skip
        }

        List<GoalPlanner.GoalStep> steps = new ArrayList<>();
        List<String> order = graph.getBuildOrder(normTarget);
        Set<String> addedStations = new HashSet<>();

        // Byproduct simulation: planks 4 per log but need 2 → surplus 2
        Map<String, Integer> simulatedInventory = new HashMap<>(surplus);
        // Seed with current inventory counts for byproduct calc
        for (String id : order) {
            simulatedInventory.put(id, getOwnedCount(id));
        }

        for (String itemId : order) {
            // Determine need after byproduct
            Integer needRaw = missing.get(itemId);
            boolean isTarget = itemId.equals(normTarget);
            if (needRaw == null && !isTarget) continue;
            if (needRaw == null) needRaw = quantity;

            // Check if simulated inventory already covers it
            int simulatedHave = simulatedInventory.getOrDefault(itemId, 0);
            int stillNeed = needRaw - (simulatedHave - getOwnedCount(itemId)); // simplified
            // Actually just use needRaw for step generation, surplus handled via outputCount

            var node = graph.getNode(itemId);
            boolean isRaw = node == null || node.isRaw();

            // Station injection before crafted steps
            if (!isRaw && node != null && node.station != null && !addedStations.contains(node.station)) {
                if (!hasNearbyStation(node.station)) {
                    // Need to craft/place station first
                    var stationRecipe = db.getRecipe(node.station);
                    if (stationRecipe != null) {
                        steps.add(new GoalPlanner.GoalStep("CraftModule", Map.of("recipe", node.station, "count", 1), "Craft station " + node.station));
                    } else {
                        steps.add(new GoalPlanner.GoalStep("AreaMineModule", Map.of("target", node.station, "count", 1), "Acquire station " + node.station));
                    }
                    addedStations.add(node.station);
                    warnings.add("Requires station: " + node.station);
                }
            }

            if (isRaw) {
                String module = mapRawToModule(itemId);
                Map<String, Object> settings = new HashMap<>();
                settings.put("target", itemId);
                settings.put("count", needRaw);
                // Add Y-level hint from biome ore tables
                String yHint = getYLevelHint(itemId);
                if (yHint != null) settings.put("yHint", yHint);
                steps.add(new GoalPlanner.GoalStep(module, settings, "Gather " + needRaw + "x " + itemId));
                // Simulate production for byproduct
                simulatedInventory.merge(itemId, needRaw, Integer::sum);
            } else {
                // Crafted — check yield: if recipe yields 4 planks per 1 log but we need 2, we still produce 4 → surplus 2
                var recipe = db.getRecipe(itemId);
                int outCount = recipe != null ? recipe.outputCount : 1;
                int craftsNeeded = (int) Math.ceil((double) needRaw / outCount);
                int produced = craftsNeeded * outCount;
                int surplusProduced = produced - needRaw;
                if (surplusProduced > 0) {
                    simulatedInventory.merge(itemId, surplusProduced, Integer::sum);
                }
                Map<String, Object> settings = new HashMap<>();
                settings.put("recipe", itemId);
                settings.put("count", craftsNeeded);
                if (node.type != null) settings.put("station", node.type.name());
                steps.add(new GoalPlanner.GoalStep(getModuleForRecipe(node), settings, "Craft " + craftsNeeded + "x " + itemId + " (" + needRaw + " needed)"));
                simulatedInventory.merge(itemId, produced, Integer::sum);
            }
        }

        // Fuel injection: sum all smelting needs
        int totalSmeltCount = 0;
        for (GoalPlanner.GoalStep step : steps) {
            String recipe = (String) step.settings.get("recipe");
            if (recipe != null) {
                var r = db.getRecipe(recipe);
                if (r != null && (r.type == RecipeDatabase.RecipeType.SMELTING || r.type == RecipeDatabase.RecipeType.BLASTING)) {
                    int cnt = (int) step.settings.getOrDefault("count", 1);
                    totalSmeltCount += cnt;
                }
            }
            String target = (String) step.settings.get("target");
            if (target != null && isSmeltable(target)) {
                int cnt = (int) step.settings.getOrDefault("count", 1);
                totalSmeltCount += cnt;
            }
        }
        if (totalSmeltCount > 0) {
            int fuelNeeded = (int) Math.ceil(totalSmeltCount / 8.0); // 1 coal per 8 smelts
            int fuelHave = getOwnedCount("coal") + getOwnedCount("charcoal") + getOwnedCount("lava_bucket") * 100;
            if (fuelHave < fuelNeeded) {
                int deficit = fuelNeeded - fuelHave;
                steps.add(0, new GoalPlanner.GoalStep("AreaMineModule", Map.of("target", "coal", "count", deficit), "Gather fuel " + deficit + "x coal for " + totalSmeltCount + " smelts"));
                warnings.add("Fuel deficit: need " + deficit + " more coal for " + totalSmeltCount + " smelts");
            }
        }

        // Tool durability simulation
        int estimatedToolUses = estimateToolUses(missing);
        ToolDurabilityCheck durability = checkToolDurability(estimatedToolUses);
        if (durability.willBreak) {
            String spareTier = getSpareToolTier(durability.currentTool);
            steps.add(0, new GoalPlanner.GoalStep("CraftModule", Map.of("recipe", spareTier + "_pickaxe", "count", 1), "Craft spare " + spareTier + "_pickaxe (durability: " + durability.remaining + " uses left, need " + estimatedToolUses + ")"));
            warnings.add("Tool will break mid-task: " + durability.currentTool + " has " + durability.remaining + " uses, need " + estimatedToolUses);
        }

        // Shulker math: if total items > 2304 (36*64), need shulker
        int totalItems = missing.values().stream().mapToInt(Integer::intValue).sum();
        if (totalItems > 2304) {
            int shulkersNeeded = (int) Math.ceil((totalItems - 2304) / 1728.0); // 27*64 per shulker
            if (getOwnedCount("shulker_box") < shulkersNeeded) {
                steps.add(steps.size() - 1, new GoalPlanner.GoalStep("CraftModule", Map.of("recipe", "shulker_box", "count", shulkersNeeded), "Craft " + shulkersNeeded + "x shulker_box for " + totalItems + " items"));
                warnings.add("Inventory overflow: need " + shulkersNeeded + " shulker boxes for " + totalItems + " items");
            }
        }

        // Multi-path groundwork: log best path choice
        String pathChoice = selectBestPath(normTarget);
        VoidClientMod.LOGGER.info("PrerequisiteResolver: " + normTarget + " x" + quantity + " -> " + steps.size() + " steps, missing=" + missing + ", path=" + pathChoice + ", warnings=" + warnings);

        double estimatedMinutes = graph.estimateGatherTime(normTarget, quantity);
        return new ResolvedPlan(normTarget, quantity, steps, missing, estimatedMinutes, warnings);
    }

    public ResolvedPlan resolve(String targetId) { return resolve(targetId, 1); }

    private boolean hasNearbyStation(String station) {
        try {
            var mc = MinecraftClient.getInstance();
            if (mc.player == null || mc.world == null) return false;
            BlockPos pos = mc.player.getBlockPos();
            // Map station to block
            String blockId = switch (station) {
                case "crafting_table" -> "crafting_table";
                case "furnace", "blast_furnace" -> "furnace";
                case "smithing_table" -> "smithing_table";
                case "stonecutter" -> "stonecutter";
                case "brewing_stand" -> "brewing_stand";
                case "anvil" -> "anvil";
                case "enchanting_table" -> "enchanting_table";
                default -> station;
            };
            net.minecraft.block.Block block = Registries.BLOCK.get(Identifier.of("minecraft", blockId));
            var found = WorldScanner.getInstance().findBlocksCached(pos, 16, block);
            return found != null && !found.isEmpty();
        } catch (Exception e) {
            return false;
        }
    }

    private boolean isSmeltable(String id) {
        return Set.of("iron_ingot","gold_ingot","copper_ingot","glass","cooked_beef","cooked_chicken","cooked_porkchop","charcoal","netherite_scrap","stone").contains(normalize(id));
    }

    private String mapRawToModule(String itemId) {
        String id = normalize(itemId);
        // Dimension-aware: nether items should use NetherMine even if in overworld (will trigger portal)
        boolean isNetherItem = id.contains("nether") || id.contains("ancient_debris") || id.contains("quartz") || id.contains("blackstone") || id.contains("basalt") || id.contains("warped") || id.contains("crimson") || id.contains("soul_sand") || id.contains("glowstone");
        if (isNetherItem) {
            // Check if player is already in nether — if not, resolver will need to inject portal via warnings
            try {
                var mc = MinecraftClient.getInstance();
                if (mc.world != null && mc.world.getRegistryKey() != net.minecraft.world.World.NETHER) {
                    // Still return NetherMineModule — GoalPlanner will handle dimension travel
                }
            } catch (Exception ignored) {}
            return "NetherMineModule";
        }
        if (id.contains("log") || id.contains("planks") || id.contains("stick")) return "TreeFarmModule";
        if (id.contains("cobblestone") || id.contains("stone") || id.contains("deepslate") || id.contains("ore") || id.contains("diamond") || id.contains("obsidian") || id.contains("sand") || id.contains("gravel") || id.contains("tuff") || id.contains("granite") || id.contains("diorite") || id.contains("andesite")) return "AreaMineModule";
        if (id.contains("wheat") || id.contains("carrot") || id.contains("potato") || id.contains("beetroot") || id.contains("kelp") || id.contains("cactus") || id.contains("sugar_cane") || id.contains("bamboo") || id.contains("pumpkin") || id.contains("melon") || id.contains("cocoa") || id.contains("sweet_berries") || id.contains("glow_berries")) return "CropFarmModule";
        if (id.contains("string") || id.contains("bone") || id.contains("gunpowder") || id.contains("spider_eye") || id.contains("slime") || id.contains("ghast") || id.contains("blaze") || id.contains("ender_pearl") || id.contains("breeze_rod") || id.contains("wind_charge") || id.contains("wither_skeleton_skull")) return "MobGrinderModule";
        if (id.contains("leather") || id.contains("feather") || id.contains("beef") || id.contains("chicken") || id.contains("porkchop") || id.contains("mutton") || id.contains("rabbit") || id.contains("egg") || id.contains("honey") || id.contains("scute") || id.contains(" Wool") || id.contains("milk")) return "AnimalFarmModule";
        if (id.contains("prismarine") || id.contains("nautilus") || id.contains("heart_of_the_sea") || id.contains("sponge")) return "GuardianFarmModule";
        if (id.contains("chorus") || id.contains("shulker") || id.contains("end_stone") || id.contains("purpur")) return "EndFarmModule";
        if (id.contains("coal") || id.contains("iron") || id.contains("gold") || id.contains("copper") || id.contains("emerald") || id.contains("lapis") || id.contains("redstone") || id.contains("amethyst")) return "AreaMineModule";
        return "AreaMineModule";
    }

    private String getModuleForRecipe(ResourceDependencyGraph.ResourceNode node) {
        if (node == null) return "CraftModule";
        return switch (node.type) {
            case SMELTING, BLASTING, SMOKING -> "AutoSmeltModule";
            case SMITHING -> "SmithingModule";
            case STONECUTTING -> "StonecutterModule";
            case BREWING -> "BrewingModule";
            case CAMPFIRE -> "CampfireModule";
            default -> "CraftModule";
        };
    }

    private String getYLevelHint(String itemId) {
        String id = normalize(itemId);
        if (id.contains("diamond") || id.contains("redstone")) return "Y=-59 deepslate optimal";
        if (id.contains("iron") ) return "Y=15 or Y=-23";
        if (id.contains("gold") && id.contains("ore")) return "Y=-16 nether or Y=32 badlands";
        if (id.contains("copper")) return "Y=48";
        if (id.contains("lapis")) return "Y=0";
        if (id.contains("ancient_debris")) return "Y=15 nether";
        if (id.contains("quartz")) return "Nether Y=60+";
        if (id.contains("emerald")) return "Mountain Y=236";
        return null;
    }

    private int estimateToolUses(Map<String,Integer> missing) {
        int uses = 0;
        for (var e : missing.entrySet()) {
            String id = e.getKey();
            if (id.contains("ore") || id.contains("stone") || id.contains("deepslate") || id.contains("obsidian") || id.contains("ancient_debris")) {
                uses += e.getValue();
            }
            if (id.contains("log")) uses += e.getValue() * 2; // wood also uses axe
        }
        return uses;
    }

    private static class ToolDurabilityCheck {
        boolean willBreak;
        String currentTool;
        int remaining;
    }

    private ToolDurabilityCheck checkToolDurability(int estimatedUses) {
        ToolDurabilityCheck check = new ToolDurabilityCheck();
        check.willBreak = false;
        check.remaining = Integer.MAX_VALUE;
        check.currentTool = "unknown";
        try {
            var mc = MinecraftClient.getInstance();
            if (mc.player == null) return check;
            ItemStack hand = mc.player.getMainHandStack();
            if (hand == null || hand.isEmpty() || !hand.isDamageable()) return check;
            int damage = hand.getDamage();
            int max = hand.getMaxDamage();
            int remaining = max - damage;
            check.currentTool = Registries.ITEM.getId(hand.getItem()).getPath();
            int unbreakingLevel = 0;
            try {
                var enchantRegistry = mc.world.getRegistryManager().get(net.minecraft.registry.RegistryKeys.ENCHANTMENT);
                var unbreakingEntry = enchantRegistry.getEntry(Enchantments.UNBREAKING).orElse(null);
                if (unbreakingEntry != null) {
                    unbreakingLevel = net.minecraft.enchantment.EnchantmentHelper.getLevel(unbreakingEntry, hand);
                }
            } catch (Exception ignored) {}
            double effectiveRemaining = remaining * (unbreakingLevel + 1);
            boolean hasMending = false;
            try {
                var reg = mc.world.getRegistryManager().get(net.minecraft.registry.RegistryKeys.ENCHANTMENT);
                var mendingEntry = reg.getEntry(Enchantments.MENDING).orElse(null);
                if (mendingEntry != null && net.minecraft.enchantment.EnchantmentHelper.getLevel(mendingEntry, hand) > 0) hasMending = true;
            } catch (Exception ignored) {}
            check.remaining = (int) effectiveRemaining;
            if (hasMending && effectiveRemaining < estimatedUses + 10) {
                // Mending tools can be repaired with XP — less critical, but still warn
                check.willBreak = false; // Don't force spare if mending can repair mid-task via XP
            } else {
                check.willBreak = effectiveRemaining < estimatedUses + 10;
            }
        } catch (Exception ignored) {}
        return check;
    }

    private String getSpareToolTier(String currentTool) {
        if (currentTool.contains("netherite")) return "netherite";
        if (currentTool.contains("diamond")) return "diamond";
        if (currentTool.contains("iron")) return "iron";
        if (currentTool.contains("stone")) return "stone";
        return "iron"; // default reasonable tier
    }

    private String selectBestPath(String targetId) {
        try {
            var graph = ResourceDependencyGraph.getInstance();
            var paths = graph.getAlternativePaths(targetId);
            if (paths.isEmpty()) return "single path";
            // Polished scoring: weigh by biome + PatternLearner historic yield + dimension + inventory
            var mc = MinecraftClient.getInstance();
            String biomeId = "unknown";
            double biomeMultiplier = 1.0;
            if (mc.world != null && mc.player != null) {
                var biomeEntry = mc.world.getBiome(mc.player.getBlockPos());
                biomeId = biomeEntry.getKey().map(k -> k.getValue().getPath()).orElse("unknown");
                // Desert → sand-related paths cheaper, Badlands → gold cheaper, Mountains → emerald cheaper
                if (biomeId.contains("desert") && targetId.contains("sand")) biomeMultiplier = 0.5;
                if (biomeId.contains("badlands") && targetId.contains("gold")) biomeMultiplier = 0.6;
                if (biomeId.contains("mountain") && targetId.contains("emerald")) biomeMultiplier = 0.5;
                if (biomeId.contains("swamp") && targetId.contains("slime")) biomeMultiplier = 0.5;
                if (biomeId.contains("nether") && targetId.contains("quartz")) biomeMultiplier = 0.7;
            }
            double yieldFactor = 1.0;
            try {
                var learner = PatternLearner.getInstance();
                var mc2 = MinecraftClient.getInstance();
                BlockPos center = mc2.player != null ? mc2.player.getBlockPos() : BlockPos.ORIGIN;
                var veins = learner.getKnownOreVeins(targetId, center, 128);
                if (veins != null && !veins.isEmpty()) yieldFactor = 0.8;
            } catch (Exception ignored) {}

            // Score each path: cost * biomeMultiplier * yieldFactor, also penalize dimension travel
            ResourceDependencyGraph.AlternativePath best = null;
            double bestScore = Double.MAX_VALUE;
            for (var p : paths) {
                double score = p.estimatedCost * biomeMultiplier * yieldFactor;
                // Penalize nether paths if not in nether (need portal)
                if (p.description.toLowerCase().contains("nether") && mc.world != null && mc.world.getRegistryKey() != net.minecraft.world.World.NETHER) score *= 1.3;
                // Penalize paths needing emeralds if player has none
                if (p.description.toLowerCase().contains("emerald") && getOwnedCount("emerald") == 0) score *= 1.5;
                if (score < bestScore) { bestScore = score; best = p; }
            }
            if (best == null) best = paths.get(0);
            return best.description + " (biome=" + biomeId + " score=" + String.format("%.2f", bestScore) + " yieldFactor=" + yieldFactor + ")";
        } catch (Exception e) {
            return "error selecting path: " + e.getMessage();
        }
    }

    private int getOwnedCount(String itemId) {
        try {
            // Check containers first for expanded count (chests within 16 blocks)
            int containerCount = getContainerCount(itemId);
            Item item = resolveItem(itemId);
            if (item != null) {
                int base = InventoryManager.getInstance().getItemCount(item);
                return base + containerCount;
            }
            if (itemId.startsWith("#")) {
                var db = RecipeDatabase.getInstance();
                int sum = 0;
                for (String variant : db.expandTag(itemId)) {
                    Item vItem = resolveItem(variant);
                    if (vItem != null) sum += InventoryManager.getInstance().getItemCount(vItem);
                    sum += getContainerCount(variant);
                }
                return sum;
            }
            return containerCount;
        } catch (Exception ignored) {}
        return 0;
    }

    /** Scan nearby chests/barrels/shulkers within 16 blocks and count matching items */
    private int getContainerCount(String itemId) {
        try {
            var mc = MinecraftClient.getInstance();
            if (mc.world == null || mc.player == null) return 0;
            BlockPos center = mc.player.getBlockPos();
            // Use WorldScanner to find containers quickly
            var scanner = WorldScanner.getInstance();
            // Find chest/barrel/shulker blocks within 16
            List<BlockPos> containers = new ArrayList<>();
            // Check known container blocks
            net.minecraft.block.Block[] containerBlocks = new net.minecraft.block.Block[]{
                net.minecraft.block.Blocks.CHEST, net.minecraft.block.Blocks.TRAPPED_CHEST,
                net.minecraft.block.Blocks.BARREL, net.minecraft.block.Blocks.SHULKER_BOX,
                net.minecraft.block.Blocks.WHITE_SHULKER_BOX, net.minecraft.block.Blocks.ENDER_CHEST
            };
            containers.addAll(scanner.findBlocksCached(center, 16, containerBlocks));
            // Also check for any shulker color variant via direct scan
            int total = 0;
            Item targetItem = resolveItem(itemId);
            if (targetItem == null) return 0;
            for (BlockPos pos : containers) {
                try {
                    BlockEntity be = mc.world.getBlockEntity(pos);
                    if (be instanceof ChestBlockEntity chest) {
                        for (int i = 0; i < chest.size(); i++) {
                            ItemStack stack = chest.getStack(i);
                            if (!stack.isEmpty() && stack.getItem() == targetItem) total += stack.getCount();
                        }
                    } else if (be instanceof BarrelBlockEntity barrel) {
                        for (int i = 0; i < barrel.size(); i++) {
                            ItemStack stack = barrel.getStack(i);
                            if (!stack.isEmpty() && stack.getItem() == targetItem) total += stack.getCount();
                        }
                    } else if (be instanceof ShulkerBoxBlockEntity shulker) {
                        for (int i = 0; i < shulker.size(); i++) {
                            ItemStack stack = shulker.getStack(i);
                            if (!stack.isEmpty() && stack.getItem() == targetItem) total += stack.getCount();
                        }
                    }
                } catch (Exception ignored) {}
                if (total > 576) break; // Cap to avoid scanning too many
            }
            return total;
        } catch (Exception e) { return 0; }
    }

    private Item resolveItem(String id) {
        try {
            String norm = normalize(id);
            Identifier ident = Identifier.of("minecraft", norm);
            if (Registries.ITEM.containsId(ident)) return Registries.ITEM.get(ident);
            return RecipeDatabase.resolveItem(id);
        } catch (Exception e) { return null; }
    }

    private String normalize(String id) {
        if (id == null) return "";
        String s = id.toLowerCase().trim();
        if (s.contains(":")) s = s.substring(s.indexOf(':')+1);
        if (s.startsWith("#")) s = s.substring(1);
        return s;
    }
}
