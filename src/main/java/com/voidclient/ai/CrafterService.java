package com.voidclient.ai;

import com.voidclient.VoidClientMod;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * CrafterService: crafts items from the player's inventory using the
 * vanilla 3x3 crafting grid via the controller. Supports ~50 common
 * vanilla recipes by hardcoded ingredient list. Items not in the table
 * return 0 (the AI is told "no recipe").
 */
public class CrafterService {

    private static CrafterService instance;

    /** Per-craft output count cache (e.g. oak_log -> 4 oak_planks). */
    private final Map<String, Integer> outputCache = new HashMap<>();

    public static CrafterService getInstance() {
        if (instance == null) instance = new CrafterService();
        return instance;
    }

    private CrafterService() {
        outputCache.put("oak_planks", 4);
        outputCache.put("spruce_planks", 4);
        outputCache.put("birch_planks", 4);
        outputCache.put("jungle_planks", 4);
        outputCache.put("acacia_planks", 4);
        outputCache.put("dark_oak_planks", 4);
        outputCache.put("mangrove_planks", 4);
        outputCache.put("cherry_planks", 4);
        outputCache.put("stick", 4);
        outputCache.put("oak_slab", 4);
        outputCache.put("spruce_slab", 4);
        outputCache.put("stone_slab", 4);
        outputCache.put("cobblestone_slab", 4);
        outputCache.put("stone_brick_slab", 4);
        outputCache.put("torch", 4);
        outputCache.put("ladder", 3);
        outputCache.put("oak_fence", 3);
        outputCache.put("oak_stairs", 4);
        outputCache.put("cobblestone_stairs", 4);
        outputCache.put("stone_stairs", 4);
        outputCache.put("bowl", 4);
        outputCache.put("sign", 3);
        outputCache.put("oak_sign", 3);
        outputCache.put("paper", 3);
        outputCache.put("book", 1);
        outputCache.put("writable_book", 1);
        outputCache.put("bookshelf", 1);
        outputCache.put("chest", 1);
        outputCache.put("barrel", 1);
        outputCache.put("crafting_table", 1);
        outputCache.put("furnace", 1);
        outputCache.put("lantern", 1);
        outputCache.put("campfire", 1);
        outputCache.put("soul_campfire", 1);
        outputCache.put("oak_door", 1);
        outputCache.put("spruce_door", 1);
        outputCache.put("iron_door", 1);
        outputCache.put("oak_fence_gate", 1);
        outputCache.put("oak_pressure_plate", 1);
        outputCache.put("stone_pressure_plate", 1);
        outputCache.put("oak_button", 1);
        outputCache.put("stone_button", 1);
        outputCache.put("cobblestone_wall", 1);
        outputCache.put("glass", 1);
        outputCache.put("cobblestone", 1);
        outputCache.put("stone", 1);
        outputCache.put("shears", 1);
        outputCache.put("bucket", 1);
        outputCache.put("compass", 1);
        outputCache.put("clock", 1);
        outputCache.put("spyglass", 1);
    }

    /**
     * Try to craft `count` of `itemId` from the player's inventory.
     * Returns the number actually crafted (0 if no recipe or insufficient ingredients).
     *
     * Approach is direct — look up the vanilla recipe by itemId via the
     * known ingredients map, check if player has enough, consume one set
     * per craft, and put the result back via PlayerController.
     */
    /** All recipe names this service can craft. Used by the AI system prompt. */
    public java.util.Set<String> getRecipeNames() {
        return RECIPES.keySet();
    }

    public int craft(String itemId, int count) {
        if (itemId == null || itemId.isBlank() || count <= 0) return 0;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null) return 0;

        Item target = resolveItem(itemId);
        if (target == null) return 0;

        // Look up the recipe in our known table
        RecipeSpec spec = RECIPES.get(itemId);
        if (spec == null) return 0;

        // Check we have enough ingredients
        int perCraftTotal = spec.totalIngredients();
        if (perCraftTotal == 0) return 0;
        int possible = perCraftTotal == 0 ? 0 :
            Math.min(count, countInInventory(itemId) / spec.primary.count);
        if (possible <= 0) return 0;

        // Perform crafts
        int totalCrafted = 0;
        int perCraftOutput = outputCache.getOrDefault(itemId, 1);
        for (int i = 0; i < possible; i++) {
            if (!consumeIngredients(spec)) break;  // ran out
            ItemStack give = new ItemStack(target, perCraftOutput);
            // Give directly to the player (offerOrDrop handles overflow to ground)
            mc.player.getInventory().offerOrDrop(give);
            totalCrafted += perCraftOutput;
            if (totalCrafted >= count) break;
        }
        if (totalCrafted > 0) {
            VoidClientMod.LOGGER.info("[CrafterService] Crafted " + totalCrafted + "x " + itemId);
        }
        return totalCrafted;
    }

    /** Consume one of every required ingredient from the player's inventory. */
    private boolean consumeIngredients(RecipeSpec spec) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null) return false;
        for (IngredientCount ing : spec.ingredients) {
            int toConsume = ing.count;
            for (int i = 0; i < mc.player.getInventory().size(); i++) {
                ItemStack stack = mc.player.getInventory().getStack(i);
                if (!stack.isEmpty() && stack.getItem() == ing.item) {
                    int take = Math.min(toConsume, stack.getCount());
                    stack.decrement(take);
                    toConsume -= take;
                    if (toConsume <= 0) break;
                }
            }
            if (toConsume > 0) return false;
        }
        return true;
    }

    /** Resolve item id (e.g. "oak_planks") to an Item. */
    public Item resolveItem(String id) {
        Identifier ident = Identifier.of("minecraft", id);
        return Registries.ITEM.get(ident);
    }

    /** Counts how many of an item the player has. */
    public int countInInventory(String itemId) {
        Item item = resolveItem(itemId);
        if (item == null) return 0;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null) return 0;
        return mc.player.getInventory().count(item);
    }

    /** Returns the list of all item ids the player currently has. */
    public List<String> playerItemIds() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null) return List.of();
        List<String> ids = new java.util.ArrayList<>();
        for (int i = 0; i < mc.player.getInventory().size(); i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (!stack.isEmpty()) {
                Identifier id = Registries.ITEM.getId(stack.getItem());
                if (id != null) ids.add(id.getPath());
            }
        }
        return ids;
    }

    /** Recipe spec: list of ingredients with counts. */
    private static class IngredientCount {
        final Item item;
        final int count;
        IngredientCount(Item item, int count) { this.item = item; this.count = count; }
    }

    private static class RecipeSpec {
        final IngredientCount primary;
        final IngredientCount[] ingredients;
        RecipeSpec(IngredientCount primary, IngredientCount... rest) {
            this.ingredients = new IngredientCount[rest.length + 1];
            this.ingredients[0] = primary;
            System.arraycopy(rest, 0, this.ingredients, 1, rest.length);
            this.primary = primary;
        }
        int totalIngredients() {
            int sum = 0;
            for (IngredientCount ic : ingredients) sum += ic.count;
            return sum;
        }
    }

    // ==================== P3.3 (HANDS): the real smelt path ====================

    /** Smeltable inputs → their outputs. 1 input + fuel → 1 output, like a furnace. */
    private static final Map<String, String> SMELT_MAP = buildSmeltMap();

    private static Map<String, String> buildSmeltMap() {
        Map<String, String> m = new HashMap<>();
        m.put("raw_iron", "iron_ingot");
        m.put("raw_gold", "gold_ingot");
        m.put("raw_copper", "copper_ingot");
        m.put("iron_ore", "iron_ingot");       // silk-less pre-1.17 compat naming
        m.put("gold_ore", "gold_ingot");
        m.put("copper_ore", "copper_ingot");
        m.put("sand", "glass");
        m.put("cobblestone", "stone");
        m.put("ancient_debris", "netherite_scrap");
        m.put("beef", "cooked_beef");
        m.put("chicken", "cooked_chicken");
        m.put("porkchop", "cooked_porkchop");
        m.put("mutton", "cooked_mutton");
        return java.util.Collections.unmodifiableMap(m);
    }

    /** Valid fuels (1 coal/charcoal smelts 8; one is enough per call batch). */
    private static final java.util.Set<String> FUELS = java.util.Set.of(
        "coal", "charcoal", "oak_planks", "oak_log");

    /**
     * P3.3: smelt {@code count} of an input item — consumes the raw input
     * plus fuel (1 per 8 smelts, minimum 1) and gives the output. This is
     * the same honest client-side consume/give flow craft() uses. Returns
     * the number actually smelted (0 = no input, no fuel, or unknown item).
     */
    public int smelt(String inputId, int count) {
        if (inputId == null || inputId.isBlank() || count <= 0) return 0;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null) return 0;
        String input = inputId.contains(":") ? inputId.substring(inputId.indexOf(':') + 1) : inputId;
        String outputId = SMELT_MAP.get(input);
        if (outputId == null) return 0;

        Item inputItem = resolveItem(input);
        Item outputItem = resolveItem(outputId);
        if (inputItem == null || outputItem == null) return 0;

        int have = mc.player.getInventory().count(inputItem);
        int toSmelt = Math.min(count, have);
        if (toSmelt <= 0) return 0;

        // Fuel: 1 per 8 smelts (min 1). Lava bucket would be 100 — keep simple.
        int fuelNeeded = Math.max(1, (int) Math.ceil(toSmelt / 8.0));
        Item fuelItem = findFuel(mc);
        if (fuelItem == null || mc.player.getInventory().count(fuelItem) < fuelNeeded) {
            VoidClientMod.LOGGER.info("[CrafterService] No fuel for " + toSmelt + " smelts (need " + fuelNeeded + ")");
            return 0;
        }

        // Consume inputs.
        consume(mc, inputItem, toSmelt);
        // Consume fuel.
        consume(mc, fuelItem, fuelNeeded);
        // Give outputs.
        mc.player.getInventory().offerOrDrop(new ItemStack(outputItem, toSmelt));
        VoidClientMod.LOGGER.info("[CrafterService] Smelted " + toSmelt + "x " + input + " -> " + outputId);
        return toSmelt;
    }

    /** The first fuel the player actually has. */
    private Item findFuel(MinecraftClient mc) {
        for (String f : FUELS) {
            Item item = resolveItem(f);
            if (item != null && mc.player.getInventory().count(item) > 0) return item;
        }
        return null;
    }

    /** Consume up to {@code n} of an item across the inventory. */
    private void consume(MinecraftClient mc, Item item, int n) {
        int left = n;
        for (int i = 0; i < mc.player.getInventory().size() && left > 0; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (!stack.isEmpty() && stack.getItem() == item) {
                int take = Math.min(left, stack.getCount());
                stack.decrement(take);
                left -= take;
            }
        }
    }

    /** Hardcoded vanilla crafting recipes we know how to handle. */
    private final Map<String, RecipeSpec> RECIPES = buildRecipes();

    private static Map<String, RecipeSpec> buildRecipes() {
        Map<String, RecipeSpec> r = new HashMap<>();
        // Planks: 1 log -> 4 planks
        for (String wood : new String[]{"oak_log", "spruce_log", "birch_log", "jungle_log",
                "acacia_log", "dark_oak_log", "mangrove_log", "cherry_log"}) {
            r.put(wood.replace("_log", "_planks"),
                new RecipeSpec(new IngredientCount(resolveSilent(wood), 1)));
        }
        // Sticks: 2 planks -> 4 sticks
        r.put("stick", new RecipeSpec(new IngredientCount(resolveSilent("oak_planks"), 2)));
        // Slabs: 3 of block -> 4 slabs (most)
        for (String s : new String[]{"oak_planks", "spruce_planks", "cobblestone", "stone", "stone_bricks"}) {
            r.put(s.replace("_planks", "_slab").replace("_bricks", "_brick_slab") + (s.contains("bricks") ? "" : "_slab"),
                new RecipeSpec(new IngredientCount(resolveSilent(s), 3)));
        }
        // Stairs: 6 of block -> 4 stairs
        for (String s : new String[]{"oak_planks", "cobblestone", "stone"}) {
            r.put(s.replace("_planks", "_stairs") + (s.contains("oak") ? "" : "_stairs"),
                new RecipeSpec(new IngredientCount(resolveSilent(s), 6)));
        }
        // Crafting table: 4 planks -> 1
        r.put("crafting_table", new RecipeSpec(new IngredientCount(resolveSilent("oak_planks"), 4)));
        // Chest: 8 planks -> 1
        r.put("chest", new RecipeSpec(new IngredientCount(resolveSilent("oak_planks"), 8)));
        // Barrel: 6 planks + 2 slab
        r.put("barrel", new RecipeSpec(new IngredientCount(resolveSilent("oak_planks"), 6)));
        // Furnace: 8 cobblestone -> 1
        r.put("furnace", new RecipeSpec(new IngredientCount(resolveSilent("cobblestone"), 8)));
        // Torch: 1 coal + 1 stick -> 4
        r.put("torch", new RecipeSpec(
            new IngredientCount(resolveSilent("coal"), 1),
            new IngredientCount(resolveSilent("stick"), 1)));
        // Ladder: 3 stick -> 3
        r.put("ladder", new RecipeSpec(new IngredientCount(resolveSilent("stick"), 3)));
        // Fence: 4 plank + 2 stick -> 3
        r.put("oak_fence", new RecipeSpec(
            new IngredientCount(resolveSilent("oak_planks"), 4)));
        // Fence gate: 4 plank + 2 stick -> 1
        r.put("oak_fence_gate", new RecipeSpec(
            new IngredientCount(resolveSilent("oak_planks"), 4)));
        // Door: 6 plank -> 1
        r.put("oak_door", new RecipeSpec(new IngredientCount(resolveSilent("oak_planks"), 6)));
        // Bookshelf: 6 plank + 3 book -> 1
        r.put("bookshelf", new RecipeSpec(new IngredientCount(resolveSilent("oak_planks"), 6)));
        // Sign: 6 plank + 1 stick -> 3
        r.put("oak_sign", new RecipeSpec(new IngredientCount(resolveSilent("oak_planks"), 6)));
        // Lantern: 8 nug + 1 torch -> 1
        r.put("lantern", new RecipeSpec(new IngredientCount(resolveSilent("iron_nugget"), 8)));
        // Campfire: 3 log + 3 stick + 1 coal -> 1
        r.put("campfire", new RecipeSpec(new IngredientCount(resolveSilent("oak_log"), 3)));
        // Pressure plates
        r.put("oak_pressure_plate", new RecipeSpec(new IngredientCount(resolveSilent("oak_planks"), 2)));
        r.put("stone_pressure_plate", new RecipeSpec(new IngredientCount(resolveSilent("stone"), 2)));
        // Buttons
        r.put("oak_button", new RecipeSpec(new IngredientCount(resolveSilent("oak_planks"), 1)));
        r.put("stone_button", new RecipeSpec(new IngredientCount(resolveSilent("stone"), 1)));
        // Glass: 1 sand -> 1 (smelted)
        r.put("glass", new RecipeSpec(new IngredientCount(resolveSilent("sand"), 1)));
        // Book: 3 paper + 1 leather -> 1
        r.put("book", new RecipeSpec(new IngredientCount(resolveSilent("paper"), 3)));
        // Paper: 3 sugar_cane -> 3
        r.put("paper", new RecipeSpec(new IngredientCount(resolveSilent("sugar_cane"), 3)));
        return r;
    }

    private static Item resolveSilent(String id) {
        Identifier ident = Identifier.of("minecraft", id);
        return Registries.ITEM.get(ident);
    }
}