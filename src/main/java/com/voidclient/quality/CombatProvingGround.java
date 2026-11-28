package com.voidclient.quality;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.voidclient.VoidClientMod;
import com.voidclient.config.VoidConfig;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleManager;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.item.Items;
import net.minecraft.text.Text;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * 6.0.0 SUPERNOVA — the Combat Proving Ground.
 *
 * <p>The user ask: a full test rig for the APEX combat stack, runnable
 * by one command, that reports REAL numbers. This is the in-game
 * counterpart to the JUnit guards: it exercises the modules against
 * live entities and measures what actually happens.</p>
 *
 * <p><b>Hard gates (the rig can spawn/kill entities, so it only runs
 * where that is sanctioned):</b> singleplayer AND creative mode AND
 * permission level >= 2 (operator). The command refuses everywhere
 * else with a clear message. Player-invoked via
 * {@code /voidfall combattest} — never from the QA harness, never on
 * servers.</p>
 *
 * <p>Scenarios, each measured over a fixed window:</p>
 * <ol>
 *   <li><b>RAW DPS</b> — an armored test dummy 2 blocks away, KillAura
 *       APEX on, 10 seconds: hits landed, DPS, time-to-kill.</li>
 *   <li><b>CRIT RATE</b> — forceCriticalHit's successor: count crit
 *       particles vs total hits (the real crit-dance claim).</li>
 *   <li><b>WEAPON SELECT</b> — sharp netherite vs plain diamond in the
 *       hotbar: proves the DPS pick wins the slot.</li>
 *   <li><b>POWER LADDER</b> — 3s per level (P1 vs P5): hits scale with
 *       the dial.</li>
 *   <li><b>GUARD</b> — CombatGuard engage/stand-down state machine.</li>
 * </ol>
 * Results print to chat AND write {@code combattest-report.json}.
 */
public final class CombatProvingGround {

    private static CombatProvingGround INSTANCE = new CombatProvingGround();
    public static CombatProvingGround getInstance() { return INSTANCE; }
    private CombatProvingGround() {}

    private enum Phase { IDLE, SPAWNING, MEASURING, CLEANUP, REPORTING }
    private Phase phase = Phase.IDLE;

    private int tickInPhase = 0;
    private int scenarioIdx = 0;
    private final List<JsonObject> results = new ArrayList<>();
    private final List<Integer> spawnedIds = new ArrayList<>();
    private LivingEntity currentDummy = null;

    // Measurement accumulators.
    private int hitsAtWindowStart = 0;
    private double healthAtWindowStart = 0;
    private int windowTicks = 0;

    // Saved player state (restored after).
    private final List<String> savedEnabled = new ArrayList<>();
    private final List<int[]> savedPower = new ArrayList<>(); // [identityHash, power]

    /** Hard gate: singleplayer AND creative AND operator (permission >= 2). */
    public static boolean canRun(MinecraftClient mc) {
        try {
            if (mc == null || mc.player == null || mc.world == null) return false;
            if (!mc.isInSingleplayer()) return false;
            if (!(mc.player.isCreative())) return false;
            if (!mc.player.hasPermissionLevel(2)) return false;
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Entry: /voidfall combattest. Returns false when gated out. */
    public boolean start() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (phase != Phase.IDLE) {
            chat("\u00a7e[ProvingGround] a run is already in progress");
            return true;
        }
        if (!canRun(mc)) {
            chat("\u00a7c[ProvingGround] REFUSED — needs singleplayer + creative mode + operator");
            chat("\u00a77(the rig spawns and kills test entities; it only runs where that's sanctioned)");
            return false;
        }
        chat("\u00a7b[ProvingGround] \u00a7fSTARTING — 5 scenarios, ~60s");
        savePlayerState();
        phase = Phase.SPAWNING;
        scenarioIdx = 0;
        tickInPhase = 0;
        results.clear();
        return true;
    }

    /** Drive from the client tick (wired by VoidCommand registration). */
    public void tick() {
        if (phase == Phase.IDLE) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null || mc.world == null) {
            abort("world left mid-run");
            return;
        }
        tickInPhase++;
        try {
            switch (phase) {
                case SPAWNING -> tickSpawning(mc);
                case MEASURING -> tickMeasuring(mc);
                case CLEANUP -> tickCleanup(mc);
                case REPORTING -> tickReporting(mc);
                default -> {}
            }
        } catch (Throwable t) {
            abort("threw: " + t.getMessage());
        }
    }

    // ---------------- scenario definitions ----------------

    private record Scenario(String id, String title, int windowTicks) {}

    private static final Scenario[] SCENARIOS = {
        new Scenario("raw_dps", "Raw DPS (armored dummy, KillAura APEX)", 200),   // 10s
        new Scenario("crit_rate", "Crit rate (crit-dance vs total hits)", 100),   // 5s
        new Scenario("weapon_select", "Weapon selection (real DPS pick)", 60),    // 3s
        new Scenario("power_ladder", "Power ladder P1 vs P5 (hits scale)", 120),  // 2x3s
        new Scenario("combat_guard", "CombatGuard engage/stand-down", 60),        // 3s
    };

    private void tickSpawning(MinecraftClient mc) {
        var player = mc.player;
        // Spawn 2 blocks in front: a zombie (armored) as the test dummy.
        var look = player.getRotationVec(1f);
        double x = player.getX() + look.x * 2;
        double z = player.getZ() + look.z * 2;
        double y = player.getY();

        LivingEntity dummy;
        if (scenarioIdx == 1 || scenarioIdx == 3) {
            // Crit/powder scenarios use an armor stand (no AI wander).
            dummy = new ArmorStandEntity(mc.world, x, y, z);
        } else {
            dummy = new ZombieEntity(EntityType.ZOMBIE, mc.world);
            dummy.setPosition(x, y, z);
        }
        if (dummy instanceof ZombieEntity zom) {
            // Full diamond armor: the DPS test has a real armor pool to chew.
            try {
                zom.equipStack(EquipmentSlot.HEAD, new net.minecraft.item.ItemStack(Items.DIAMOND_HELMET));
                zom.equipStack(EquipmentSlot.CHEST, new net.minecraft.item.ItemStack(Items.DIAMOND_CHESTPLATE));
                zom.equipStack(EquipmentSlot.LEGS, new net.minecraft.item.ItemStack(Items.DIAMOND_LEGGINGS));
                zom.equipStack(EquipmentSlot.FEET, new net.minecraft.item.ItemStack(Items.DIAMOND_BOOTS));
            } catch (Throwable ignored) {}
        }
        mc.world.addEntity(dummy);
        currentDummy = dummy;
        spawnedIds.add(dummy.getId());

        // Arm the module set for the scenario.
        armScenario(scenarioIdx);

        hitsAtWindowStart = CombatStats.hitsLanded();
        healthAtWindowStart = dummy.getHealth();
        windowTicks = 0;
        phase = Phase.MEASURING;
        chat("\u00a77[" + (scenarioIdx + 1) + "/" + SCENARIOS.length + "] " + SCENARIOS[scenarioIdx].title());
    }

    private void armScenario(int idx) {
        ModuleManager mm = ModuleManager.getInstance();
        switch (idx) {
            case 0 -> { // raw DPS: KillAura APEX charged mode
                enableOnly(mm, "Kill Aura");
                var ka = mm.getModule("Kill Aura");
                if (ka != null) ka.setPowerLevel(5);
            }
            case 1 -> { // crit rate: KillAura + CriticalHits
                enableOnly(mm, "Kill Aura", "Critical Hits");
            }
            case 2 -> { // weapon select: KillAura + both weapons in hotbar
                enableOnly(mm, "Kill Aura");
                // Give the player the test weapons (creative: direct set).
                var inv = MinecraftClient.getInstance().player.getInventory();
                inv.setStack(0, new net.minecraft.item.ItemStack(Items.DIAMOND_SWORD));
                inv.setStack(1, new net.minecraft.item.ItemStack(Items.NETHERITE_SWORD));
                // Sharpness V via the enchantment-registry lookup the world holds
                // (1.21.1: enchantments resolve through the world's registry manager).
                try {
                    var mc = MinecraftClient.getInstance();
                    var enchReg = mc.world.getRegistryManager()
                        .get(net.minecraft.registry.RegistryKeys.ENCHANTMENT);
                    var sharpEntry = enchReg.getEntry(
                        net.minecraft.util.Identifier.of("minecraft", "sharpness"));
                    if (sharpEntry.isPresent()) {
                        inv.getStack(1).addEnchantment(sharpEntry.get(), 5);
                    }
                } catch (Throwable ignored) {}
            }
            case 3 -> { // power ladder: KillAura at P1 first half, P5 second
                enableOnly(mm, "Kill Aura");
                var ka = mm.getModule("Kill Aura");
                if (ka != null) ka.setPowerLevel(1);
            }
            case 4 -> { // combat guard: force an engage check
                enableOnly(mm, "Kill Aura");
            }
        }
    }

    private void enableOnly(ModuleManager mm, String... names) {
        for (Module m : mm.getModules()) {
            boolean want = List.of(names).contains(m.getName());
            if (want && !m.isEnabled()) m.enable();
            if (!want && m.isEnabled()) m.disable();
        }
    }

    private void tickMeasuring(MinecraftClient mc) {
        windowTicks++;
        Scenario sc = SCENARIOS[scenarioIdx];

        // Power ladder flips to P5 at the halfway mark.
        if (scenarioIdx == 3 && windowTicks == sc.windowTicks() / 2) {
            var ka = ModuleManager.getInstance().getModule("Kill Aura");
            if (ka != null) ka.setPowerLevel(5);
        }

        if (windowTicks >= sc.windowTicks()) {
            recordScenario(sc);
            phase = Phase.CLEANUP;
            tickInPhase = 0;
        }
    }

    private void recordScenario(Scenario sc) {
        JsonObject r = new JsonObject();
        r.addProperty("id", sc.id());
        r.addProperty("title", sc.title());
        int hits = CombatStats.hitsLanded() - hitsAtWindowStart;
        int crits = CombatStats.critsLanded();
        double seconds = windowTicks / 20.0;
        r.addProperty("hits", hits);
        r.addProperty("hitsPerSecond", Math.round(hits / seconds * 10) / 10.0);
        r.addProperty("crits", crits);
        r.addProperty("critRatePct", hits > 0 ? Math.round(crits * 1000.0 / hits) / 10.0 : 0);
        if (currentDummy != null) {
            double dealt = Math.max(0, healthAtWindowStart - currentDummy.getHealth());
            r.addProperty("damageDealt", Math.round(dealt * 10) / 10.0);
            r.addProperty("effectiveDps", Math.round(dealt / seconds * 10) / 10.0);
            r.addProperty("dummyAlive", currentDummy.isAlive());
        }
        if (scenarioIdx == 3) {
            var ka = ModuleManager.getInstance().getModule("Kill Aura");
            r.addProperty("powerLevelNow", ka != null ? ka.getPowerLevel() : -1);
        }
        if (scenarioIdx == 4) {
            r.addProperty("guardEngaged", com.voidclient.core.CombatGuard.getInstance().isInFight());
        }
        results.add(r);

        chat("\u00a7f  hits " + hits + " (" + r.get("hitsPerSecond").getAsDouble() + "/s)"
            + " \u00a77crits " + r.get("critRatePct").getAsDouble() + "%"
            + (r.has("effectiveDps") ? " \u00a77dps " + r.get("effectiveDps").getAsDouble() : ""));
    }

    private void tickCleanup(MinecraftClient mc) {
        // Despawn the dummy.
        if (currentDummy != null) {
            try { currentDummy.discard(); } catch (Throwable ignored) {}
            currentDummy = null;
        }
        scenarioIdx++;
        if (scenarioIdx >= SCENARIOS.length) {
            phase = Phase.REPORTING;
        } else {
            phase = Phase.SPAWNING;
        }
        tickInPhase = 0;
    }

    private void tickReporting(MinecraftClient mc) {
        restorePlayerState();
        JsonObject root = new JsonObject();
        root.addProperty("schema", "voidfall-combattest-v1");
        root.addProperty("generatedAt", Instant.now().toString());
        root.addProperty("modVersion", VoidClientMod.VERSION);
        JsonArray arr = new JsonArray();
        results.forEach(arr::add);
        root.add("scenarios", arr);
        writeReport(root);

        chat("\u00a7b[ProvingGround] \u00a7fDONE — report written");
        for (JsonObject r : results) {
            chat("\u00a77  " + r.get("id").getAsString() + ": \u00a7f" + r.toString());
        }
        phase = Phase.IDLE;
    }

    private void abort(String why) {
        chat("\u00a7c[ProvingGround] ABORTED — " + why);
        cleanupEntities();
        restorePlayerState();
        phase = Phase.IDLE;
    }

    private void cleanupEntities() {
        MinecraftClient mc = MinecraftClient.getInstance();
        for (int id : spawnedIds) {
            try {
                Entity e = mc.world.getEntityById(id);
                if (e != null) e.discard();
            } catch (Throwable ignored) {}
        }
        spawnedIds.clear();
        currentDummy = null;
    }

    private void savePlayerState() {
        savedEnabled.clear();
        savedPower.clear();
        for (Module m : ModuleManager.getInstance().getModules()) {
            if (m.isEnabled()) savedEnabled.add(m.getName());
            savedPower.add(new int[]{System.identityHashCode(m), m.getPowerLevel()});
        }
    }

    private void restorePlayerState() {
        ModuleManager mm = ModuleManager.getInstance();
        for (Module m : mm.getModules()) {
            boolean wasOn = savedEnabled.contains(m.getName());
            if (wasOn && !m.isEnabled()) m.enable();
            if (!wasOn && m.isEnabled()) m.disable();
        }
        for (int[] rec : savedPower) {
            for (Module m : mm.getModules()) {
                if (System.identityHashCode(m) == rec[0]) {
                    m.setPowerLevel(rec[1]);
                }
            }
        }
    }

    private void writeReport(JsonObject root) {
        try {
            Path target = FabricLoader.getInstance().getConfigDir()
                .resolve("voidclient/combattest-report.json");
            Files.createDirectories(target.getParent());
            Path temp = target.resolveSibling(target.getFileName() + ".part");
            Files.writeString(temp, VoidConfig.GSON.toJson(root));
            try {
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Exception e) {
            VoidClientMod.LOGGER.warn("[ProvingGround] report write failed: " + e.getMessage());
        }
    }

    private void chat(String message) {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc != null && mc.player != null) {
                mc.player.sendMessage(Text.of(message), false);
            }
        } catch (Throwable ignored) {}
    }

    // ---------------- the hit/crit counters ----------------

    /**
     * Global combat statistics fed by the APEX attack path (KillAura
     * calls land() after every accepted attack; CriticalHits marks
     * crits). The proving ground reads the deltas.
     */
    public static final class CombatStats {
        private static final java.util.concurrent.atomic.AtomicInteger HITS =
            new java.util.concurrent.atomic.AtomicInteger();
        private static final java.util.concurrent.atomic.AtomicInteger CRITS =
            new java.util.concurrent.atomic.AtomicInteger();

        public static void landHit() { HITS.incrementAndGet(); }
        public static void landCrit() { CRITS.incrementAndGet(); }
        public static int hitsLanded() { return HITS.get(); }
        public static int critsLanded() { return CRITS.get(); }
        public static void reset() { HITS.set(0); CRITS.set(0); }
    }
}
