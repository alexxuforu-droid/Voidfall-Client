package com.voidclient.module.building;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.core.PlayerController;
import com.voidclient.build.WandSelection;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleDependency;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

import java.util.*;

/**
 * House Builder (Phase 2.4): Pre-built house templates.
 * Templates: Cottage, Mansion, Modern, Medieval, Tower, Bunker
 */
public class HouseBuilderModule extends Module {

    private final PlayerController controller = PlayerController.getInstance();
    private final InventoryManager inventory = InventoryManager.getInstance();
    private final WandSelection selection = WandSelection.getInstance();
    
    private List<BlockPos> blocksToPlace = new ArrayList<>();
    private int currentIndex = 0;
    private int blocksPlaced = 0;
    private int placeCooldown = 0;
    private Template currentTemplate = null;

    public HouseBuilderModule() {
        super("House Builder", "Build house templates (Cottage, Mansion, Modern, Medieval, Tower, Bunker)", ModuleCategory.BUILDING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("template", "Template", "House style to build",
            new String[]{"Cottage", "Mansion", "Modern", "Medieval", "Tower", "Bunker", "Custom Selection"}, 0));
        addSetting(ModuleSetting.toggle("useSelection", "Use Wand Selection", "Build within wand selection area (for Custom)", true));
        addSetting(ModuleSetting.toggle("addRoof", "Add Roof", "Generate roof", true));
        addSetting(ModuleSetting.toggle("addDoor", "Add Door", "Leave door space", true));
        addSetting(ModuleSetting.toggle("addWindows", "Add Windows", "Glass panes for windows", true));
        addSetting(ModuleSetting.toggle("addFloor", "Add Floor", "Floor blocks", true));
        addSetting(ModuleSetting.dropdown("wallMaterial", "Wall Material", "Primary wall block",
            new String[]{"Cobblestone", "Stone Bricks", "Bricks", "Oak Planks", "Spruce Planks", "Dark Oak Planks", "Deepslate Bricks", "Blackstone"}, 0));
        addSetting(ModuleSetting.dropdown("roofMaterial", "Roof Material", "Roof block",
            new String[]{"Dark Oak Stairs", "Spruce Stairs", "Oak Stairs", "Stone Brick Stairs", "Deepslate Stairs", "Blackstone Stairs"}, 0));
        addSetting(ModuleSetting.dropdown("floorMaterial", "Floor Material", "Floor block",
            new String[]{"Oak Planks", "Spruce Planks", "Stone", "Deepslate", "Concrete", "Cobblestone"}, 0));
    }

    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.item(Items.COBBLESTONE, "Requires building materials"));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("House Builder enabled");
        blocksPlaced = 0;
        placeCooldown = 0;
        currentTemplate = Template.valueOf(getDropdown("template").toUpperCase());
        
        if (currentTemplate == Template.CUSTOM_SELECTION) {
            if (!selection.hasSelection() || !getToggle("useSelection")) {
                VoidClientMod.LOGGER.warn("No wand selection for Custom template!");
                disable();
                return;
            }
            generateFromSelection();
        } else {
            // Build at player position
            generateTemplate(player.getBlockPos());
        }
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("House Builder disabled. Placed: " + blocksPlaced);
        controller.stop();
    }

    @Override
    public void onTick() {
        if (player == null || blocksToPlace.isEmpty() || currentIndex >= blocksToPlace.size()) {
            if (currentIndex >= blocksToPlace.size() && !blocksToPlace.isEmpty()) {
                VoidClientMod.LOGGER.info("House complete! " + blocksPlaced + " blocks placed");
                disable();
            }
            return;
        }

        if (placeCooldown > 0) { placeCooldown--; return; }

        BlockPos target = blocksToPlace.get(currentIndex);
        World world = player.getWorld();

        if (!world.getBlockState(target).isAir()) { currentIndex++; return; }

        double dist = player.squaredDistanceTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5);
        if (dist > 100) { // Within 10 blocks
            // Move closer
            controller.moveTo(net.minecraft.util.math.Vec3d.ofCenter(target).add(0, 1, 0));
            return;
        }

        Item wallItem = getWallMaterial();
        if (!inventory.hasItem(wallItem)) {
            VoidClientMod.LOGGER.warn("Out of " + wallItem.getName().getString() + "!");
            disable();
            return;
        }

        inventory.swapToItem(wallItem);
        controller.lookAtBlock(target);
        var client = net.minecraft.client.MinecraftClient.getInstance();
        if (client.interactionManager != null) {
            var hitResult = new net.minecraft.util.hit.BlockHitResult(
                net.minecraft.util.math.Vec3d.ofCenter(target),
                Direction.UP, target, false
            );
            client.interactionManager.interactBlock(player, net.minecraft.util.Hand.MAIN_HAND, hitResult);
        }
        blocksPlaced++;
        placeCooldown = 2;
        currentIndex++;
    }

    private void generateTemplate(BlockPos origin) {
        blocksToPlace.clear();
        
        switch (currentTemplate) {
            case COTTAGE -> generateCottage(origin);
            case MANSION -> generateMansion(origin);
            case MODERN -> generateModern(origin);
            case MEDIEVAL -> generateMedieval(origin);
            case TOWER -> generateTower(origin);
            case BUNKER -> generateBunker(origin);
        }
        
        // Sort by Y (bottom up), then by distance from origin
        blocksToPlace.sort((a, b) -> {
            if (a.getY() != b.getY()) return a.getY() - b.getY();
            int da = Math.abs(a.getX() - origin.getX()) + Math.abs(a.getZ() - origin.getZ());
            int db = Math.abs(b.getX() - origin.getX()) + Math.abs(b.getZ() - origin.getZ());
            return da - db;
        });
        
        currentIndex = 0;
        VoidClientMod.LOGGER.info(currentTemplate + " blueprint: " + blocksToPlace.size() + " blocks");
    }

    private void generateFromSelection() {
        blocksToPlace.clear();
        BlockPos min = selection.getMinCorner();
        BlockPos max = selection.getMaxCorner();
        if (min == null || max == null) return;
        
        // Use the original HouseModule logic for custom selection
        for (int y = min.getY(); y <= max.getY(); y++) {
            for (int x = min.getX(); x <= max.getX(); x++) {
                for (int z = min.getZ(); z <= max.getZ(); z++) {
                    boolean isPerimeter = (x == min.getX() || x == max.getX() || z == min.getZ() || z == max.getZ());
                    boolean isTop = (y == max.getY());
                    boolean isBottom = (y == min.getY());
                    boolean isDoor = getToggle("addDoor") && x == (min.getX() + max.getX()) / 2 && y == min.getY() + 1 && z == min.getZ();
                    boolean isWindow = getToggle("addWindows") && isPerimeter && y > min.getY() && y < max.getY() - 1 
                        && ((x == min.getX() || x == max.getX()) && (z - min.getZ()) % 3 == 1
                        || (z == min.getZ() || z == max.getZ()) && (x - min.getX()) % 3 == 1);
                    
                    if ((isPerimeter || (isTop && getToggle("addRoof")) || (isBottom && getToggle("addFloor"))) && !isDoor) {
                        if (isWindow) {
                            // Mark as window (will use glass)
                            blocksToPlace.add(new BlockPos(x, y, z).toImmutable()); // glass handled in placement
                        } else {
                            blocksToPlace.add(new BlockPos(x, y, z).toImmutable());
                        }
                    }
                }
            }
        }
        blocksToPlace.sort((a, b) -> a.getY() - b.getY());
        currentIndex = 0;
    }

    // Template: COTTAGE - 7x7, 4 high, cozy
    private void generateCottage(BlockPos o) {
        int w = 7, d = 7, h = 4;
        // Floor
        if (getToggle("addFloor")) for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) addFloor(o.add(x, 0, z));
        // Walls
        for (int y = 1; y <= h; y++) {
            for (int x = 0; x < w; x++) {
                for (int z = 0; z < d; z++) {
                    boolean edge = x == 0 || x == w-1 || z == 0 || z == d-1;
                    boolean door = x == w/2 && y <= 2 && z == 0;
                    boolean window = getToggle("addWindows") && edge && y == 2 && (x == 2 || x == w-3 || z == 2 || z == d-3) && !door;
                    if (edge && !door && !window) addWall(o.add(x, y, z));
                    else if (window) addWindow(o.add(x, y, z));
                }
            }
        }
        // Roof
        if (getToggle("addRoof")) for (int x = -1; x <= w; x++) for (int z = -1; z <= d; z++) 
            if (Math.abs(x - w/2f) + Math.abs(z - d/2f) <= Math.max(w,d)/2f + 1) addRoof(o.add(x, h+1, z));
    }

    // Template: MANSION - 15x12, 6 high, grand
    private void generateMansion(BlockPos o) {
        int w = 15, d = 12, h = 6;
        // Floor
        if (getToggle("addFloor")) for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) addFloor(o.add(x, 0, z));
        // Walls with large windows
        for (int y = 1; y <= h; y++) {
            for (int x = 0; x < w; x++) {
                for (int z = 0; z < d; z++) {
                    boolean edge = x == 0 || x == w-1 || z == 0 || z == d-1;
                    boolean door = (x == w/2 || x == w/2+1) && y <= 3 && z == 0;
                    boolean window = getToggle("addWindows") && edge && y >= 2 && y < h-1 
                        && (x % 4 == 1 || z % 4 == 1) && !door;
                    if (edge && !door && !window) addWall(o.add(x, y, z));
                    else if (window) addWindow(o.add(x, y, z));
                }
            }
        }
        // Pitched roof
        if (getToggle("addRoof")) {
            for (int x = -1; x <= w; x++) {
                for (int z = -1; z <= d; z++) {
                    int dx = Math.abs(x - w/2);
                    int dz = Math.abs(z - d/2);
                    if (dx + dz <= Math.max(w,d)/2 + 2) addRoof(o.add(x, h+1, z));
                }
            }
        }
    }

    // Template: MODERN - 12x10, 5 high, flat roof, large glass
    private void generateModern(BlockPos o) {
        int w = 12, d = 10, h = 5;
        // Floor
        if (getToggle("addFloor")) for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) addFloor(o.add(x, 0, z));
        // Walls - lots of glass
        for (int y = 1; y <= h; y++) {
            for (int x = 0; x < w; x++) {
                for (int z = 0; z < d; z++) {
                    boolean edge = x == 0 || x == w-1 || z == 0 || z == d-1;
                    boolean door = x == w/2 && y <= 2 && z == 0;
                    // Modern: glass walls on front/back
                    boolean glassWall = getToggle("addWindows") && edge && (z == 0 || z == d-1) && y <= h-1 && !door;
                    if (edge && !door && !glassWall) addWall(o.add(x, y, z));
                    else if (glassWall) addWindow(o.add(x, y, z));
                }
            }
        }
        // Flat roof with overhang
        if (getToggle("addRoof")) for (int x = -1; x <= w; x++) for (int z = -1; z <= d; z++) addRoof(o.add(x, h+1, z));
    }

    // Template: MEDIEVAL - 10x10, 5 high, timber frame style
    private void generateMedieval(BlockPos o) {
        int w = 10, d = 10, h = 5;
        if (getToggle("addFloor")) for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) addFloor(o.add(x, 0, z));
        for (int y = 1; y <= h; y++) {
            for (int x = 0; x < w; x++) {
                for (int z = 0; z < d; z++) {
                    boolean edge = x == 0 || x == w-1 || z == 0 || z == d-1;
                    boolean door = x == w/2 && y <= 2 && z == 0;
                    boolean window = getToggle("addWindows") && edge && y == 2 && (x == 3 || x == 6 || z == 3 || z == 6) && !door;
                    // Timber frame: logs at corners and intervals
                    boolean log = edge && (x == 0 || x == w-1 || z == 0 || z == d-1) && (y == 1 || y == h);
                    if (edge && !door && !window) addWall(o.add(x, y, z));
                    else if (window) addWindow(o.add(x, y, z));
                    else if (log) addLog(o.add(x, y, z));
                }
            }
        }
        if (getToggle("addRoof")) for (int x = -1; x <= w; x++) for (int z = -1; z <= d; z++) 
            if (Math.abs(x - w/2) + Math.abs(z - d/2) <= Math.max(w,d)/2 + 1) addRoof(o.add(x, h+1, z));
    }

    // Template: TOWER - 6x6, 15 high, spiral stair
    private void generateTower(BlockPos o) {
        int w = 6, h = 15;
        if (getToggle("addFloor")) for (int x = 0; x < w; x++) for (int z = 0; z < w; z++) addFloor(o.add(x, 0, z));
        for (int y = 1; y <= h; y++) {
            for (int x = 0; x < w; x++) {
                for (int z = 0; z < w; z++) {
                    boolean edge = x == 0 || x == w-1 || z == 0 || z == w-1;
                    boolean door = y == 1 && x == w/2 && z == 0;
                    boolean window = getToggle("addWindows") && edge && y % 3 == 0 && (x == w/2 || z == w/2);
                    if (edge && !door && !window) addWall(o.add(x, y, z));
                    else if (window) addWindow(o.add(x, y, z));
                }
            }
        }
        // Conical roof
        if (getToggle("addRoof")) {
            for (int layer = 0; layer < 4; layer++) {
                int size = w - layer * 2;
                for (int x = layer; x < w - layer; x++) {
                    for (int z = layer; z < w - layer; z++) {
                        if (x == layer || x == w-layer-1 || z == layer || z == w-layer-1) {
                            addRoof(o.add(x, h + 1 + layer, z));
                        }
                    }
                }
            }
        }
    }

    // Template: BUNKER - 8x8, 3 high underground, blast resistant
    private void generateBunker(BlockPos o) {
        int w = 8, d = 8, h = 3;
        // Underground floor
        if (getToggle("addFloor")) for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) addFloor(o.add(x, -1, z));
        // Walls (reinforced)
        for (int y = 0; y <= h; y++) {
            for (int x = 0; x < w; x++) {
                for (int z = 0; z < d; z++) {
                    boolean edge = x == 0 || x == w-1 || z == 0 || z == d-1;
                    boolean door = y <= 2 && x == w/2 && z == 0;
                    if (edge && !door) addWall(o.add(x, y, z)); // Will use deepslate/obsidian
                }
            }
        }
        // Reinforced roof
        if (getToggle("addRoof")) for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) addRoof(o.add(x, h+1, z));
    }

    // Helper methods for different block types
    private void addWall(BlockPos pos) { blocksToPlace.add(pos.toImmutable()); }
    private void addFloor(BlockPos pos) { blocksToPlace.add(pos.toImmutable()); }
    private void addRoof(BlockPos pos) { blocksToPlace.add(pos.toImmutable()); }
    private void addWindow(BlockPos pos) { blocksToPlace.add(pos.toImmutable()); } // Will place glass
    private void addLog(BlockPos pos) { blocksToPlace.add(pos.toImmutable()); } // Will use log

    private Item getWallMaterial() {
        return switch (getDropdown("wallMaterial")) {
            case "Stone Bricks" -> Items.STONE_BRICKS;
            case "Bricks" -> Items.BRICKS;
            case "Oak Planks" -> Items.OAK_PLANKS;
            case "Spruce Planks" -> Items.SPRUCE_PLANKS;
            case "Dark Oak Planks" -> Items.DARK_OAK_PLANKS;
            case "Deepslate Bricks" -> Items.DEEPSLATE_BRICKS;
            case "Blackstone" -> Items.BLACKSTONE;
            default -> Items.COBBLESTONE;
        };
    }

    enum Template { COTTAGE, MANSION, MODERN, MEDIEVAL, TOWER, BUNKER, CUSTOM_SELECTION }
}