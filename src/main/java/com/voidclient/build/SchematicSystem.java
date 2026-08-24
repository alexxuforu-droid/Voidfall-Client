package com.voidclient.build;

import com.voidclient.VoidClientMod;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.BlockPos;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Schematic System - Define builds as simple text patterns and place them in-world.
 */
public class SchematicSystem {

    private static SchematicSystem instance;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private Map<String, Schematic> templates = new HashMap<>();
    private Map<Character, Block> blockPalette = new HashMap<>();

    public static class Schematic {
        public String name;
        public String[] layers; // Each layer is a 2D grid of characters
        public Map<Character, String> palette; // Character -> block ID mapping
        public int width, height, depth;

        public Schematic(String name, String[] layers, Map<Character, String> palette) {
            this.name = name;
            this.layers = layers;
            this.palette = palette;
            this.depth = layers.length;
            if (layers.length > 0) {
                this.height = layers[0].length();
                this.width = layers[0].isEmpty() ? 0 : layers[0].length();
            }
        }
    }

    private SchematicSystem() {
        loadDefaultTemplates();
    }

    public static SchematicSystem getInstance() {
        if (instance == null) instance = new SchematicSystem();
        return instance;
    }

    /** Get block positions for a schematic placed at origin */
    public List<BlockPos> generatePositions(Schematic schematic, BlockPos origin) {
        List<BlockPos> positions = new ArrayList<>();
        if (schematic == null || schematic.layers == null) return positions;

        for (int y = 0; y < schematic.layers.length; y++) {
            String layer = schematic.layers[y];
            for (int z = 0; z < layer.length(); z++) {
                char c = layer.charAt(z);
                if (c == ' ' || c == '.') continue; // Air/empty

                Block block = resolveBlock(schematic.palette, c);
                if (block != null && block != Blocks.AIR) {
                    positions.add(origin.add(0, y, z));
                }
            }
        }

        return positions;
    }

    /** Resolve a character to a Block using the schematic palette */
    private Block resolveBlock(Map<Character, String> palette, char c) {
        if (palette == null || !palette.containsKey(c)) return null;

        String blockId = palette.get(c);
        return Registries.BLOCK.get(net.minecraft.util.Identifier.of(blockId));
    }

    /** Create a schematic from a wand selection */
    public Schematic captureSchematic(String name, WandSelection selection) {
        if (!selection.hasSelection()) return null;

        BlockPos min = selection.getMinCorner();
        BlockPos max = selection.getMaxCorner();
        if (min == null || max == null) return null;

        int height = max.getY() - min.getY() + 1;
        int depth = max.getZ() - min.getZ() + 1;
        int width = max.getX() - min.getX() + 1;

        Map<Character, String> palette = new HashMap<>();
        Map<String, Character> reversePalette = new HashMap<>();
        char nextChar = 'A';

        String[] layers = new String[height];

        for (int y = 0; y < height; y++) {
            StringBuilder sb = new StringBuilder();
            for (int z = 0; z < depth; z++) {
                var state = net.minecraft.client.MinecraftClient.getInstance().world.getBlockState(min.add(0, y, z));
                String id = Registries.BLOCK.getId(state.getBlock()).toString();

                if (id.equals("minecraft:air")) {
                    sb.append(' ');
                } else {
                    Character existing = reversePalette.get(id);
                    if (existing == null) {
                        if (nextChar > 'Z') nextChar = 'a';
                        existing = nextChar++;
                        palette.put(existing, id);
                        reversePalette.put(id, existing);
                    }
                    sb.append(existing);
                }
            }
            layers[y] = sb.toString();
        }

        Schematic schematic = new Schematic(name, layers, palette);
        templates.put(name, schematic);
        VoidClientMod.LOGGER.info("Captured schematic: " + name + " (" + width + "x" + height + "x" + depth + ")");
        return schematic;
    }

    /** Get a template by name */
    public Schematic getTemplate(String name) {
        return templates.get(name);
    }

    /** Get all template names */
    public List<String> getTemplateNames() {
        return new ArrayList<>(templates.keySet());
    }

    /** Load built-in templates */
    private void loadDefaultTemplates() {
        // Simple house template
        Map<Character, String> housePalette = new HashMap<>();
        housePalette.put('W', "minecraft:cobblestone");
        housePalette.put('D', "minecraft:oak_door");
        housePalette.put('R', "minecraft:oak_planks");
        housePalette.put(' ', "minecraft:air");

        templates.put("Small House", new Schematic("Small House", new String[]{
            "WWWWW",
            "WWWWW",
            "WWWWW",
            "WWDWW"
        }, housePalette));

        // Simple wall
        Map<Character, String> wallPalette = new HashMap<>();
        wallPalette.put('C', "minecraft:cobblestone");
        wallPalette.put(' ', "minecraft:air");

        templates.put("Cobble Wall", new Schematic("Cobble Wall", new String[]{
            "CCCCC",
            "CCCCC",
            "CCCCC"
        }, wallPalette));

        VoidClientMod.LOGGER.info("Loaded " + templates.size() + " schematic templates");
    }

    /** Save a schematic to file */
    public void saveSchematic(Schematic schematic) {
        try {
            Path dir = FabricLoader.getInstance().getConfigDir().resolve("voidclient/schematics");
            Files.createDirectories(dir);

            JsonObject obj = new JsonObject();
            obj.addProperty("name", schematic.name);

            JsonArray layersArr = new JsonArray();
            for (String layer : schematic.layers) {
                layersArr.add(layer);
            }
            obj.add("layers", layersArr);

            JsonObject paletteObj = new JsonObject();
            for (var entry : schematic.palette.entrySet()) {
                paletteObj.addProperty(String.valueOf(entry.getKey()), entry.getValue());
            }
            obj.add("palette", paletteObj);

            Files.writeString(dir.resolve(schematic.name + ".json"), GSON.toJson(obj));
            VoidClientMod.LOGGER.info("Schematic saved: " + schematic.name);
        } catch (IOException e) {
            VoidClientMod.LOGGER.error("Failed to save schematic", e);
        }
    }
}
