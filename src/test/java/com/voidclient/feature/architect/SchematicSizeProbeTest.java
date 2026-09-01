package com.voidclient.feature.architect;

import com.voidclient.ai.SchematicLibrary.BlockEntry;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * Diagnostic companion for the codec size work — not a contract test.
 * Prints intermediate payload sizes so format decisions are driven by
 * data, not guesses. Excluded from CI-style assertions.
 */
class SchematicSizeProbeTest {

    @Test
    void probeSizes() {
        List<BlockEntry> wall = new ArrayList<>();
        for (int x = 0; x < 50; x++) {
            for (int y = 0; y < 10; y++) {
                String mat = (y == 4) ? "glass" : "stone_bricks";
                wall.add(new BlockEntry(x, y, 0, mat));
                wall.add(new BlockEntry(x, y, 1, mat));
            }
        }
        String code = SchematicCode.encode("wall", wall);
        System.out.println("PROBE wall code length: " + code.length() + " chars");
        System.out.println("PROBE wall code: " + code);

        // Small structure for reference.
        List<BlockEntry> hut = new ArrayList<>();
        for (int x = 0; x < 5; x++)
            for (int y = 0; y < 4; y++)
                for (int z = 0; z < 5; z++)
                    hut.add(new BlockEntry(x, y, z, (y == 0) ? "oak_planks" : "air"));
        String hc = SchematicCode.encode("hut", hut);
        System.out.println("PROBE hut(100) code length: " + hc.length());
    }
}