package com.voidclient.module;

import net.minecraft.item.Item;

/**
 * A dependency that a module requires to function.
 * If any dependency is not met, the module will auto-disable with a warning.
 */
public class ModuleDependency {

    public enum Type {
        /** Module requires a specific item in inventory */
        ITEM,
        /** Module requires another module to be active */
        MODULE_ACTIVE,
        /** Module requires player health above threshold */
        MIN_HEALTH,
        /** Module requires player to be in a specific dimension (overworld/nether/end) */
        DIMENSION,
        /** Module requires a specific tool type (pickaxe, axe, sword) in hotbar */
        TOOL,
        /** Module requires the player to NOT be in combat (no hostile mobs nearby) */
        NOT_IN_COMBAT
    }

    private final Type type;
    private final String description;

    // ITEM type
    private Item requiredItem;
    private int requiredCount = 1;

    // MODULE_ACTIVE type
    private String requiredModuleName;

    // MIN_HEALTH type
    private float minHealth = 0f;

    // DIMENSION type
    private String requiredDimension; // "overworld", "the_nether", "the_end"

    // TOOL type
    private ToolType requiredToolType;

    public enum ToolType { PICKAXE, AXE, SWORD, SHOVEL, BOW, TRIDENT }

    // --- Factory methods ---

    public static ModuleDependency item(Item item, String description) {
        ModuleDependency d = new ModuleDependency(Type.ITEM, description);
        d.requiredItem = item;
        return d;
    }

    public static ModuleDependency item(Item item, int count, String description) {
        ModuleDependency d = new ModuleDependency(Type.ITEM, description);
        d.requiredItem = item;
        d.requiredCount = count;
        return d;
    }

    public static ModuleDependency moduleActive(String moduleName, String description) {
        ModuleDependency d = new ModuleDependency(Type.MODULE_ACTIVE, description);
        d.requiredModuleName = moduleName;
        return d;
    }

    public static ModuleDependency minHealth(float health, String description) {
        ModuleDependency d = new ModuleDependency(Type.MIN_HEALTH, description);
        d.minHealth = health;
        return d;
    }

    public static ModuleDependency dimension(String dimension, String description) {
        ModuleDependency d = new ModuleDependency(Type.DIMENSION, description);
        d.requiredDimension = dimension;
        return d;
    }

    public static ModuleDependency tool(ToolType toolType, String description) {
        ModuleDependency d = new ModuleDependency(Type.TOOL, description);
        d.requiredToolType = toolType;
        return d;
    }

    public static ModuleDependency notInCombat(String description) {
        return new ModuleDependency(Type.NOT_IN_COMBAT, description);
    }

    private ModuleDependency(Type type, String description) {
        this.type = type;
        this.description = description;
    }

    // --- Check if dependency is met ---

    /**
     * Check if this dependency is currently met.
     * @param module the module requesting the check (for accessing player/world)
     * @return true if the dependency is satisfied
     */
    public boolean isMet(Module module) {
        if (module.client == null || module.client.player == null) return false;
        var player = module.client.player;
        var world = player.getWorld();

        return switch (type) {
            case ITEM -> {
                int count = 0;
                var inv = player.getInventory();
                for (int i = 0; i < inv.size(); i++) {
                    if (inv.getStack(i).getItem() == requiredItem) {
                        count += inv.getStack(i).getCount();
                    }
                }
                yield count >= requiredCount;
            }
            case MODULE_ACTIVE -> {
                Module required = ModuleManager.getInstance().getModule(requiredModuleName);
                yield required != null && required.isEnabled();
            }
            case MIN_HEALTH -> player.getHealth() >= minHealth;
            case DIMENSION -> {
                if (world == null) yield false;
                String dimKey = world.getRegistryKey().getValue().getPath();
                yield dimKey.equals(requiredDimension);
            }
            case TOOL -> {
                var inv = player.getInventory();
                boolean hasTool = false;
                for (int i = 0; i < 9; i++) { // hotbar only
                    var stack = inv.getStack(i);
                    if (stack.isEmpty()) continue;
                    hasTool = switch (requiredToolType) {
                        case PICKAXE -> stack.isSuitableFor(world.getBlockState(player.getBlockPos()));
                        case AXE -> stack.getItem().toString().contains("axe");
                        case SWORD -> stack.getItem().toString().contains("sword");
                        case SHOVEL -> stack.getItem().toString().contains("shovel");
                        case BOW -> stack.getItem().toString().contains("bow") || stack.getItem().toString().contains("crossbow");
                        case TRIDENT -> stack.getItem().toString().contains("trident");
                    };
                    if (hasTool) break;
                }
                yield hasTool;
            }
            case NOT_IN_COMBAT -> {
                var mobs = world.getEntitiesByClass(
                    net.minecraft.entity.mob.MobEntity.class,
                    player.getBoundingBox().expand(10),
                    mob -> !mob.isRemoved() && mob instanceof net.minecraft.entity.mob.Monster
                );
                yield mobs.isEmpty();
            }
        };
    }

    // --- Getters ---

    public Type getType() { return type; }
    public String getDescription() { return description; }
    public Item getRequiredItem() { return requiredItem; }
    public int getRequiredCount() { return requiredCount; }
    public String getRequiredModuleName() { return requiredModuleName; }
    public float getMinHealth() { return minHealth; }
    public String getRequiredDimension() { return requiredDimension; }
    public ToolType getRequiredToolType() { return requiredToolType; }

    /** Human-readable summary of this dependency */
    public String getSummary() {
        return switch (type) {
            case ITEM -> "Requires " + requiredCount + "x " + requiredItem.getName().getString();
            case MODULE_ACTIVE -> "Requires '" + requiredModuleName + "' to be active";
            case MIN_HEALTH -> "Requires health >= " + (int) minHealth;
            case DIMENSION -> "Requires dimension: " + requiredDimension;
            case TOOL -> "Requires " + requiredToolType.name().toLowerCase() + " in hotbar";
            case NOT_IN_COMBAT -> "Disables when hostile mobs are nearby";
        };
    }
}
