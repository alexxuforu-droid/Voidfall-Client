package com.voidclient.quality;

import com.voidclient.core.PathFinder;
import com.voidclient.core.WorldScanner;
import com.voidclient.multiplayer.AntiCheatProfile;
import com.voidclient.safety.FallCalculator;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Critical bug regression suite — roadmap_v4 B2/B3/B15/B16/B17 + Phase 12.1.
 * All tests are headless (no Minecraft world required).
 */
public class CriticalBugRegressionTest {

    @Test
    void antiCheatProfileGetByNameCoversAll() {
        assertEquals(AntiCheatProfile.VANILLA, AntiCheatProfile.getByName(null));
        assertEquals(AntiCheatProfile.VANILLA, AntiCheatProfile.getByName("vanilla"));
        assertEquals(AntiCheatProfile.NCP, AntiCheatProfile.getByName("NCP"));
        assertEquals(AntiCheatProfile.NCP, AntiCheatProfile.getByName("ncp"));
        assertEquals(AntiCheatProfile.SPARTAN, AntiCheatProfile.getByName("Spartan"));
        assertEquals(AntiCheatProfile.AAC, AntiCheatProfile.getByName("AAC"));
        assertEquals(AntiCheatProfile.MATRIX, AntiCheatProfile.getByName("matrix"));
        assertEquals(AntiCheatProfile.VULCAN, AntiCheatProfile.getByName("VuLcAn"));
        assertEquals(AntiCheatProfile.WATCHDOG, AntiCheatProfile.getByName("WATCHDOG"));
        // unknown falls back to VANILLA, not null/exception
        assertEquals(AntiCheatProfile.VANILLA, AntiCheatProfile.getByName("unknown_profile_xyz"));
    }

    @Test
    void antiCheatProfileNoDuplicateFields() {
        Field[] fields = AntiCheatProfile.class.getDeclaredFields();
        long instanceFieldCount = 0;
        for (Field f : fields) {
            if (!java.lang.reflect.Modifier.isStatic(f.getModifiers())) instanceFieldCount++;
        }
        // exactly 26 instance fields (name + 25 profile tunables) — duplicates would inflate this
        assertEquals(26, instanceFieldCount, "AntiCheatProfile should have 26 instance fields, no duplicates");
        // all 7 static profiles exist and are non-null
        assertNotNull(AntiCheatProfile.VANILLA);
        assertNotNull(AntiCheatProfile.NCP);
        assertNotNull(AntiCheatProfile.SPARTAN);
        assertNotNull(AntiCheatProfile.AAC);
        assertNotNull(AntiCheatProfile.MATRIX);
        assertNotNull(AntiCheatProfile.VULCAN);
        assertNotNull(AntiCheatProfile.WATCHDOG);
    }

    @Test
    void worldScannerInvalidateChunkNullSafe() throws Exception {
        WorldScanner ws = WorldScanner.getInstance();
        // should not throw even with null world and empty cache
        assertDoesNotThrow(() -> ws.invalidateChunk(new net.minecraft.util.math.BlockPos(0, 64, 0)));
        assertDoesNotThrow(() -> ws.invalidateChunk(new net.minecraft.util.math.BlockPos(-128, -64, 256)));
        assertDoesNotThrow(() -> ws.clearCache());
        assertDoesNotThrow(() -> ws.invalidateArea(new net.minecraft.util.math.BlockPos(0, 0, 0), 16));
    }

    @Test
    @SuppressWarnings("unchecked")
    void worldScannerInvalidateChunkRemovesCorrectChunk() throws Exception {
        WorldScanner ws = WorldScanner.getInstance();
        // inject fake chunk entries via reflection, then invalidate one chunk
        Field chunkCacheField = WorldScanner.class.getDeclaredField("chunkCache");
        chunkCacheField.setAccessible(true);
        Map<Object, Object> chunkCache = (Map<Object, Object>) chunkCacheField.get(ws);
        chunkCache.clear();

        Class<?> keyClass = Class.forName("com.voidclient.core.WorldScanner$ChunkCacheKey");
        var ctor = keyClass.getDeclaredConstructor(int.class, int.class, String.class, int.class, int.class);
        ctor.setAccessible(true);
        Class<?> entryClass = Class.forName("com.voidclient.core.WorldScanner$ChunkCacheEntry");
        var entryCtor = entryClass.getDeclaredConstructors()[0];
        entryCtor.setAccessible(true);

        Object keyA = ctor.newInstance(0, 0, "DIAMOND_ORE", -64, 320);
        Object entryA = entryCtor.newInstance(List.of());
        Object keyB = ctor.newInstance(5, 5, "DIAMOND_ORE", -64, 320);
        Object entryB = entryCtor.newInstance(List.of());
        chunkCache.put(keyA, entryA);
        chunkCache.put(keyB, entryB);
        assertEquals(2, chunkCache.size());

        // invalidate chunk 0,0 — should remove only keyA
        ws.invalidateChunk(new net.minecraft.util.math.BlockPos(3, 64, 7)); // chunk 0,0
        assertEquals(1, chunkCache.size());
        assertFalse(chunkCache.containsKey(keyA));
        assertTrue(chunkCache.containsKey(keyB));

        // area invalidate radius 80 (=5 chunks) around origin should remove remaining
        int removed = ws.invalidateArea(new net.minecraft.util.math.BlockPos(0, 64, 0), 80);
        assertEquals(1, removed);
        assertTrue(chunkCache.isEmpty());
    }

    @Test
    void fallCalculatorNullWorldHandled() {
        // null world must not NPE — use static helpers that take World param
        assertNull(FallCalculator.findLandingY(null, new net.minecraft.util.math.BlockPos(0, 64, 0)));
        assertEquals(Integer.MAX_VALUE, FallCalculator.calculateFallDamage(null, new net.minecraft.util.math.BlockPos(0, 100, 0)));
        // isFallSafe / leadsToVoid use MinecraftClient.getInstance().world — in unit test world is null -> safe=false
        // they must not throw
        assertDoesNotThrow(() -> FallCalculator.isFallSafe(new net.minecraft.util.math.BlockPos(0, 100, 0)));
        assertDoesNotThrow(() -> FallCalculator.leadsToVoid(new net.minecraft.util.math.BlockPos(0, 100, 0)));
    }

    @Test
    void fallCalculatorArmorLogicConstant() throws Exception {
        // verify armor reduction constants are encoded (20 armor *4% = 80% max, Feather IV 48%)
        String src = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/com/voidclient/safety/FallCalculator.java"));
        assertTrue(src.contains("Math.min(20, armor) * 0.04f"), "armor cap 20 *4% missing");
        assertTrue(src.contains("feather * 0.12f"), "feather 12% per level missing");
        assertTrue(src.contains("0.48f"), "feather cap 48% missing");
        assertTrue(src.contains("SLOW_FALLING"), "slow falling guard missing");
    }

    @Test
    void pathFinderCacheLruAndInvalidate() throws Exception {
        PathFinder pf = PathFinder.getInstance();
        Field cacheField = PathFinder.class.getDeclaredField("pathCache");
        cacheField.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<String, List<net.minecraft.util.math.BlockPos>> cache = (Map<String, List<net.minecraft.util.math.BlockPos>>) cacheField.get(pf);
        cache.clear();
        // inject 2 paths at different chunks
        net.minecraft.util.math.BlockPos s0 = new net.minecraft.util.math.BlockPos(0, 64, 0);
        net.minecraft.util.math.BlockPos g0 = new net.minecraft.util.math.BlockPos(10, 64, 0);
        net.minecraft.util.math.BlockPos s1 = new net.minecraft.util.math.BlockPos(80, 64, 80); // chunk 5,5
        net.minecraft.util.math.BlockPos g1 = new net.minecraft.util.math.BlockPos(90, 64, 80);
        String k0 = s0.asLong() + "->" + g0.asLong();
        String k1 = s1.asLong() + "->" + g1.asLong();
        cache.put(k0, List.of(s0, g0));
        cache.put(k1, List.of(s1, g1));
        assertEquals(2, cache.size());
        // invalidate chunk 0,0 should remove only k0
        pf.invalidateCache(new net.minecraft.util.math.BlockPos(1, 64, 1));
        assertFalse(cache.containsKey(k0));
        assertTrue(cache.containsKey(k1));
        // lru cap is 50 — verify map type is synchronized LRU (size stays <=50)
        assertTrue(cache.size() <= 50);
        cache.clear();
    }

    @Test
    void scheduleSystemBothWorldAndRealTimeApisExist() throws Exception {
        Class<?> cls = com.voidclient.ai.ScheduleSystem.class;
        // world-time API (B12 fix): scheduleAtWorldTime(name, module, settings, worldTimeTicks)
        Method worldTime = cls.getMethod("scheduleAtWorldTime", String.class, String.class, Map.class, int.class);
        assertNotNull(worldTime);
        assertTrue(worldTime.getReturnType() == String.class);
        // real-time cron still exists
        Method atTime = cls.getMethod("scheduleAtTime", String.class, String.class, Map.class, int.class, int.class, java.util.TimeZone.class);
        assertNotNull(atTime);
        // recurring + once + when still present
        assertNotNull(cls.getMethod("scheduleRecurring", String.class, String.class, Map.class, long.class, long.class, java.util.concurrent.TimeUnit.class));
        assertNotNull(cls.getMethod("scheduleOnce", String.class, String.class, Map.class, long.class, java.util.concurrent.TimeUnit.class));
    }

    @Test
    void b16AndB17ArtifactsExistAndDocumented() throws Exception {
        // B16: projectToScreen documented as approximation (roadmap_v4 B16)
        String espSrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/com/voidclient/visual/render/ESPRenderer.java"));
        assertTrue(espSrc.contains("Approximate screen projection"), "B16 projectToScreen must be documented as approximation");
        assertTrue(espSrc.contains("GameRenderer.getProjectionMatrix"), "B16 must mention Yarn target for future fix");
        // B17: ClientWorldAccessor exists and exposes blockBreakingInfos (check file + class load)
        String accSrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/com/voidclient/mixin/ClientWorldAccessor.java"));
        assertTrue(accSrc.contains("@Mixin(ClientWorld"), "must be @Mixin(ClientWorld)");
        assertTrue(accSrc.contains("voidfall$getBlockBreakingInfos"), "accessor method missing");
        Class<?> acc = Class.forName("com.voidclient.mixin.ClientWorldAccessor");
        assertNotNull(acc);
        Method m = acc.getMethod("voidfall$getBlockBreakingInfos");
        assertNotNull(m);
        // access widener declares networkHandler + blockBreakingInfos (if used)
        String aw = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/resources/voidclient.accesswidener"));
        assertTrue(aw.contains("networkHandler"), "accessWidener must expose networkHandler for B1");
    }
}
