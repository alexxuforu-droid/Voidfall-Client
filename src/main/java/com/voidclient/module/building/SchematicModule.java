package com.voidclient.module.building;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.core.PathFinder;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.registry.Registries;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.io.*;
import java.util.*;

public class SchematicModule extends Module {

    private final PlayerController controller = PlayerController.getInstance();
    private final PathFinder pathFinder = PathFinder.getInstance();
    private final InventoryManager inventory = InventoryManager.getInstance();

    private int buildCooldown = 0;
    private int blocksLoaded = 0;
    private int blocksPlaced = 0;

    private List<BlockData> schematic;
    private BlockPos pasteOrigin;
    private int currentPasteIndex;
    private BlockPos targetPos;
    private boolean movingToTarget = false;
    private boolean isPasting = false;
    private File schematicFile;

    public SchematicModule() {
        super("Schematic v2", "Load and paste schematic files (.schematic, .nbt)", ModuleCategory.BUILDING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("enabled", "Enabled", "Toggle schematic", false));
        addSetting(ModuleSetting.dropdown("mode", "Mode", "Operation mode",
            new String[]{"Load", "Paste", "Clear"}, 0));
        addSetting(ModuleSetting.toggle("ignoreAir", "Ignore Air", "Don't paste air blocks", true));
        addSetting(ModuleSetting.dropdown("rotation", "Rotation", "Paste rotation",
            new String[]{"None", "90°", "180°", "270°"}, 0));
        addSetting(ModuleSetting.toggle("mirrorX", "Mirror X", "Mirror on X axis", false));
        addSetting(ModuleSetting.toggle("mirrorZ", "Mirror Z", "Mirror on Z axis", false));
        addSetting(ModuleSetting.number("maxPerTick", "Max Per Tick", "Maximum blocks to paste per tick", 1, 10, 3));
    }

    @Override
    protected void registerDependencies() {
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Schematic v2 enabled");
        blocksLoaded = 0;
        blocksPlaced = 0;
        currentPasteIndex = 0;
        isPasting = false;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Schematic v2 disabled. Loaded: " + blocksLoaded + ", Placed: " + blocksPlaced);
        controller.stop();
        pathFinder.stopPathing();
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (!getToggle("enabled")) return;
        if (buildCooldown > 0) { buildCooldown--; return; }

        String mode = getDropdown("mode");

        switch (mode) {
            case "Load" -> loadSchematic();
            case "Paste" -> performPaste();
            case "Clear" -> clearSchematic();
        }
    }

    private void loadSchematic() {
        // In a real implementation, this would open a file dialog or use a configured path
        // For now, we'll try to load from a default location
        File schematicDir = new File("schematics");
        if (!schematicDir.exists()) {
            schematicDir.mkdirs();
        }

        File[] files = schematicDir.listFiles((dir, name) -> name.endsWith(".schematic") || name.endsWith(".nbt"));
        if (files == null || files.length == 0) {
            VoidClientMod.LOGGER.warn("No schematic files found in schematics/ folder");
            disable();
            return;
        }

        // Load the first file found
        schematicFile = files[0];
        loadFromFile(schematicFile);
        disable();
    }

    private void loadFromFile(File file) {
        try {
            schematic = new ArrayList<>();
            blocksLoaded = 0;

            NbtCompound root;
            NbtSizeTracker tracker = NbtSizeTracker.ofUnlimitedBytes();
            if (file.getName().endsWith(".nbt")) {
                try (FileInputStream fis = new FileInputStream(file)) {
                    root = NbtIo.readCompressed(fis, tracker);
                }
            } else {
                // .schematic format (legacy)
                try (FileInputStream fis = new FileInputStream(file)) {
                    root = NbtIo.readCompressed(fis, tracker);
                }
            }

            // Parse schematic data
            // New NBT format (Structure files)
            if (root.contains("palette") && root.contains("blocks")) {
                parseNewFormat(root);
            }
            // Legacy Schematic format
            else if (root.contains("Blocks") && root.contains("Data")) {
                parseLegacyFormat(root);
            }

            VoidClientMod.LOGGER.info("Loaded schematic: " + file.getName() + " (" + blocksLoaded + " blocks)");
        } catch (IOException e) {
            VoidClientMod.LOGGER.error("Failed to load schematic: " + e.getMessage());
        }
    }

    private void parseNewFormat(NbtCompound root) {
        // Structure file format (1.13+)
        NbtList palette = root.getList("palette", 10);
        NbtList blocks = root.getList("blocks", 10);

        for (int i = 0; i < blocks.size(); i++) {
            NbtCompound blockEntry = blocks.getCompound(i);
            int stateIndex = blockEntry.getInt("state");
            NbtCompound pos = blockEntry.getCompound("pos");
            BlockPos relPos = new BlockPos(pos.getInt("x"), pos.getInt("y"), pos.getInt("z"));

            if (stateIndex >= 0 && stateIndex < palette.size()) {
                NbtCompound stateEntry = palette.getCompound(stateIndex);
                String name = stateEntry.getString("Name");
                Identifier id = Identifier.tryParse(name);
                Block block = id != null ? Registries.BLOCK.get(id) : null;

                if (block != null && block != Blocks.AIR) {
                    BlockState state = block.getDefaultState();
                    // Properties would need to be parsed from stateEntry
                    schematic.add(new BlockData(relPos, state, null));
                    blocksLoaded++;
                }
            }
        }
    }

    private void parseLegacyFormat(NbtCompound root) {
        // Legacy .schematic format - simplified, not fully supported in 1.21.1
        VoidClientMod.LOGGER.warn("Legacy .schematic format not fully supported in 1.21.1");
        // The legacy format uses numeric block IDs which don't map directly in 1.21.1
        // For full support, a block ID mapping table would be needed
    }

    private void performPaste() {
        if (schematic == null || schematic.isEmpty()) {
            VoidClientMod.LOGGER.warn("No schematic loaded! Use Load mode first.");
            disable();
            return;
        }

        if (!isPasting) {
            if (pasteOrigin == null) {
                pasteOrigin = player.getBlockPos();
            }
            isPasting = true;
            currentPasteIndex = 0;
            blocksPlaced = 0;
        }

        int placedThisTick = 0;
        while (currentPasteIndex < schematic.size() && placedThisTick < getNumber("maxPerTick")) {
            BlockData data = schematic.get(currentPasteIndex);
            BlockPos placePos = calculatePastePosition(data.pos());

            if (placeBlock(placePos, data.state())) {
                blocksPlaced++;
                placedThisTick++;
            }
            currentPasteIndex++;
        }

        if (currentPasteIndex >= schematic.size()) {
            VoidClientMod.LOGGER.info("Paste complete! Placed " + blocksPlaced + " blocks");
            isPasting = false;
            disable();
        }

        buildCooldown = 2;
    }

    private void clearSchematic() {
        schematic = null;
        schematicFile = null;
        pasteOrigin = null;
        blocksLoaded = 0;
        blocksPlaced = 0;
        isPasting = false;
        VoidClientMod.LOGGER.info("Schematic cleared");
        disable();
    }

    private BlockPos calculatePastePosition(BlockPos relPos) {
        BlockPos pos = relPos;

        int rot = getDropdownIndex("rotation");
        for (int i = 0; i < rot; i++) {
            pos = new BlockPos(-pos.getZ(), pos.getY(), pos.getX());
        }

        if (getToggle("mirrorX")) pos = new BlockPos(-pos.getX(), pos.getY(), pos.getZ());
        if (getToggle("mirrorZ")) pos = new BlockPos(pos.getX(), pos.getY(), -pos.getZ());

        return pasteOrigin.add(pos);
    }

    private boolean placeBlock(BlockPos pos, BlockState state) {
        World world = player.getWorld();
        if (world == null) return false;

        Block block = state.getBlock();

        if (getToggle("ignoreAir") && block == Blocks.AIR) return true;

        BlockState currentState = world.getBlockState(pos);
        if (currentState.getBlock() == block) return true;

        if (!inventory.hasItem(block.asItem())) {
            return false;
        }

        double distSq = player.squaredDistanceTo(Vec3d.ofCenter(pos));
        if (distSq > 9) {
            if (!movingToTarget || !targetPos.equals(pos)) {
                targetPos = pos;
                pathFinder.findPath(player.getBlockPos(), pos);
                movingToTarget = true;
            }
            return false;
        }

        movingToTarget = false;
        inventory.swapToItem(block.asItem());
        controller.lookAtBlock(pos);
        controller.placeBlock(pos, Direction.DOWN);
        return true;
    }

    public void setPasteOrigin(BlockPos pos) { this.pasteOrigin = pos; isPasting = false; }

    public int getBlocksLoaded() { return blocksLoaded; }
    public int getBlocksPlaced() { return blocksPlaced; }
    public int getSchematicSize() { return schematic != null ? schematic.size() : 0; }
    public int getProgress() {
        if (schematic == null || schematic.isEmpty()) return 0;
        return (int) ((currentPasteIndex / (double) schematic.size()) * 100);
    }
    public boolean hasSchematic() { return schematic != null && !schematic.isEmpty(); }

    private record BlockData(BlockPos pos, BlockState state, NbtCompound entityData) {}

    private int getDropdownIndex(String id) {
        ModuleSetting s = getSetting(id);
        return s != null ? s.getDropdownIndex() : 0;
    }
}