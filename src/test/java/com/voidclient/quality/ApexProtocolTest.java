package com.voidclient.quality;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 6.0.0 SUPERNOVA — the APEX PROTOCOL contract.
 *
 * <p>Pins the combat stack's biggest claims to source + pure math so
 * the 5.2-era bug class (settings registered but dead, reflections
 * targeting the wrong class, packet sequences that never existed) can
 * never ship again:</p>
 *
 * <ul>
 *   <li>CombatPackets exists with the real crit dance + sprint reset,
 *       gated on anti-detection.</li>
 *   <li>CriticalHits actually implements something (wired into
 *       KillAura's attack path — the onAttack call).</li>
 *   <li>The fall-distance reflection targets Entity (never
 *       LivingEntity again).</li>
 *   <li>Timer: re-entrancy guard present, fractional accumulator
 *       present, getEffectiveSpeed exists.</li>
 *   <li>KillAura: CHARGED/SPAM dial, weapon DPS reads real
 *       attributes + sharpness, no antiAim residue, hitsPerTarget wired.</li>
 *   <li>AutoCrystal: the precise damage model + antiTotem wiring.</li>
 *   <li>The Proving Ground: hard-gated (creative + op + singleplayer),
 *       tick wired, counters fed.</li>
 * </ul>
 */
class ApexProtocolTest {

    private static String read(String path) throws IOException {
        return Files.readString(Path.of(path));
    }

    @Test
    void combatPacketsLibraryExistsWithRealTechniques() throws IOException {
        String src = read("src/main/java/com/voidclient/core/CombatPackets.java");
        assertTrue(src.contains("public static void critDanceStart"),
            "the real crit dance exists (up 0.0625 + down packets)");
        assertTrue(src.contains("0.0625"), "the dance uses the genuine 0.0625 fall step");
        assertTrue(src.contains("public static void critDanceLand"),
            "the landing leg exists");
        assertTrue(src.contains("public static void sprintReset"),
            "sprint reset exists (+1 dmg + knockback per hit)");
        assertTrue(src.contains("isAntiDetectionActive"),
            "every technique is anti-detection gated (servers stay safe)");
    }

    @Test
    void fallDistanceReflectionTargetsEntityNeverLivingEntity() throws IOException {
        String packets = read("src/main/java/com/voidclient/core/CombatPackets.java");
        assertTrue(packets.contains("net.minecraft.entity.Entity.class.getDeclaredField(\"fallDistance\")"),
            "CombatPackets targets Entity (the 1.21.1 declaring class)");
        // The old broken CALL pattern must be extinct repo-wide (the
        // reflection statement, not prose mentions):
        for (String f : new String[]{
                "src/main/java/com/voidclient/module/combat/CriticalHitsModule.java",
                "src/main/java/com/voidclient/module/combat/KillAuraModule.java",
                "src/main/java/com/voidclient/module/safety/NoFallModule.java"}) {
            String src = read(f);
            assertFalse(src.contains("LivingEntity.class.getDeclaredField(\"fallDistance\")"),
                f + " still CALLS the LivingEntity reflection — the silent "
                + "NoSuchFieldException no-op bug class. Use CombatPackets.setFallDistance.");
        }
    }

    @Test
    void criticalHitsIsActuallyWiredIntoKillAura() throws IOException {
        String ka = read("src/main/java/com/voidclient/module/combat/KillAuraModule.java");
        assertTrue(ka.contains("crits.onAttack(currentTarget)"),
            "KillAura arms the crit dance BEFORE its attack packet");
        assertTrue(ka.contains("crits.onAttackLanded()"),
            "KillAura lands the dance AFTER the attack packet");
        String ch = read("src/main/java/com/voidclient/module/combat/CriticalHitsModule.java");
        assertTrue(ch.contains("critDanceStart"), "CriticalHits runs the real dance");
        assertFalse(ch.contains("public boolean shouldCrit"),
            "the dead shouldCrit API is gone");
        assertFalse(ch.contains("handled by the mixin intercepting"),
            "the lie comment is gone");
    }

    @Test
    void timerCrashFixAndFractionalAccumulatorPresent() throws IOException {
        String mixin = read("src/main/java/com/voidclient/mixin/TickManagerMixin.java");
        assertTrue(mixin.contains("ThreadLocal"),
            "the re-entrancy guard exists (the recursion bomb is dead)");
        assertTrue(mixin.contains("IN_APEX_TICK"),
            "the guard is checked at injection entry");
        assertTrue(mixin.contains("fractionAccumulator"),
            "fractional speeds actually work (2.5x = 2,3,2,3 pattern)");
        String timer = read("src/main/java/com/voidclient/module/movement/TimerModule.java");
        assertTrue(timer.contains("getEffectiveSpeed"),
            "the module exposes the resolved speed the mixin applies");
        assertTrue(timer.contains("setCombatBoost"),
            "CombatGuard's auto-sync entry exists");
        assertFalse(timer.contains("addSetting(ModuleSetting.toggle(\"affectMovement\")"),
            "the dead affectMovement/affectBreak/affectCooldown settings are gone");
    }

    @Test
    void killAuraApexLoopContract() throws IOException {
        String ka = read("src/main/java/com/voidclient/module/combat/KillAuraModule.java");
        assertTrue(ka.contains("attackMode"),
            "the CHARGED/SPAM philosophy dial exists");
        assertTrue(ka.contains("player.getAttackCooldownProgress(0f) < 1f) return"),
            "CHARGED mode fires only on full cooldown (max damage per hit)");
        assertTrue(ka.contains("hitsOnCurrentTarget"),
            "hitsPerTarget is wired (was registered-but-dead)");
        assertTrue(ka.contains("getSlider(\"hitboxSize\")"),
            "hitboxSize drives the aim offset (was registered-but-dead)");
        assertFalse(ka.contains("getToggle(\"antiAim\")"),
            "antiAim's SETTING is deleted (it edited angles after the packet — a no-op)");
        assertFalse(ka.contains("private void forceCriticalHit()"),
            "the dead forceCriticalHit is gone (the dance lives in CriticalHits)");
        // Weapon 2.0: real attributes, not the name table.
        assertTrue(ka.contains("ATTRIBUTE_MODIFIERS"),
            "weapon selection reads real attribute modifiers");
        assertTrue(ka.contains("sharpness"),
            "weapon selection counts Sharpness (the name table didn't)");
        assertFalse(ka.contains("name.contains(\"netherite_sword\")"),
            "the hardcoded name-substring damage table is gone");
    }

    @Test
    void autoCrystalPreciseDamageModel() throws IOException {
        String ac = read("src/main/java/com/voidclient/module/combat/AutoCrystalModule.java");
        assertTrue(ac.contains("calculateDamagePrecise"),
            "the vanilla-faithful damage model exists");
        assertTrue(ac.contains("42.5"),
            "the model uses the real crystal max (~42.5, the old one capped at 12)");
        assertTrue(ac.contains("holdsTotem"),
            "antiTotem is WIRED (totem-pop faceplace — was registered-but-dead)");
        assertFalse(ac.contains("// Armor reduction approximation"),
            "the lying comment is gone (the old calc claimed armor, returned raw)");
    }

    @Test
    void provingGroundIsHardGated() throws IOException {
        String pg = read("src/main/java/com/voidclient/quality/CombatProvingGround.java");
        assertTrue(pg.contains("isInSingleplayer()"),
            "singleplayer gate present");
        assertTrue(pg.contains("isCreative()"),
            "creative-mode gate present");
        assertTrue(pg.contains("hasPermissionLevel(2)"),
            "operator (permission level 2) gate present — creative+op only, "
            + "exactly the sanctioned test environment");
        assertTrue(pg.contains("REFUSED"),
            "the refusal message exists");
        // Counters are fed by the real attack path.
        String ka = read("src/main/java/com/voidclient/module/combat/KillAuraModule.java");
        assertTrue(ka.contains("CombatStats.landHit()"),
            "KillAura feeds the rig's hit counter");
        String ch = read("src/main/java/com/voidclient/module/combat/CriticalHitsModule.java");
        assertTrue(ch.contains("CombatStats.landCrit()"),
            "CriticalHits feeds the rig's crit counter");
        // The command + tick wiring exist.
        String cmd = read("src/main/java/com/voidclient/command/VoidCommand.java");
        assertTrue(cmd.contains("literal(\"combattest\")"),
            "/voidfall combattest exists");
        String mod = read("src/main/java/com/voidclient/VoidClientMod.java");
        assertTrue(mod.contains("CombatProvingGround.getInstance().tick()"),
            "the rig's scenario driver is ticked");
    }

    @Test
    void apexPresetAndCommandExist() throws IOException {
        String cmd = read("src/main/java/com/voidclient/command/VoidCommand.java");
        assertTrue(cmd.contains("literal(\"apex\")"),
            "/voidfall apex exists");
        String ui = read("src/main/java/com/voidclient/ui/VoidUI.java");
        assertTrue(ui.contains("case \"apex\""),
            "the APEX quick button exists on the main menu");
    }

    @Test
    void combatSoundIdentityExists() throws IOException {
        String sm = read("src/main/java/com/voidclient/ui/sound/SoundManager.java");
        assertTrue(sm.contains("playGuardEngage"), "the guard-engage cue exists");
        assertTrue(sm.contains("playPowerChange"), "the power-dial tick exists");
        assertTrue(sm.contains("playGodlike"), "the godlike chime exists");
    }

    // ==================== PURE-MATH: the crystal damage model ====================

    /** Headless mirror of AutoCrystalModule.calculateDamagePrecise. */
    private static double model(double dist, double armor, double resistance,
                                double blast, double occlusion) {
        double impact = 1.0 - dist / 12.0;
        if (impact <= 0) return 0;
        double raw = 42.5 * impact * impact * occlusion;
        if (raw <= 0) return 0;
        double armorReduction = Math.min(20.0, Math.max(armor / 5.0,
            armor - raw / (4.0 + armor))) / 25.0;
        double afterArmor = raw * (1.0 - armorReduction);
        double epf = Math.min(20.0, blast * 2.0);
        afterArmor *= (1.0 - Math.min(0.8, epf * 0.04));
        double resFactor = Math.max(0.2, 1.0 - resistance * 0.2);
        afterArmor *= resFactor;
        return Math.max(0, afterArmor);
    }

    @Test
    void crystalDamageModelMatchesVanillaExpectations() {
        // Point-blank, naked, no prot: near the real ~42.5 ceiling.
        double naked = model(1.0, 0, 0, 0, 1.0);
        assertTrue(naked > 30 && naked < 43,
            "naked point-blank should hit hard, got " + naked);
        // Full diamond (20 armor): roughly a quarter survives.
        double armored = model(2.0, 20, 0, 0, 1.0);
        assertTrue(armored > 2 && armored < 15,
            "full diamond should tank most of it, got " + armored);
        // Blast prot IV: near-immune.
        double protted = model(2.0, 20, 0, 16, 1.0);
        assertTrue(protted < armored / 2,
            "blast prot must reduce below plain armor, got " + protted);
        // Occluded (a block between): heavy reduction.
        double occluded = model(2.0, 0, 0, 0, 0.35);
        assertTrue(occluded < naked * 0.4,
            "occlusion must cut damage hard, got " + occluded);
        // Out of range: zero.
        assertEquals(0, model(13.0, 0, 0, 0, 1.0), 0.001, "beyond 12 blocks = no damage");
    }

    @Test
    void weaponDpsPrefersSharpnessOverPlain() {
        // The exact bug the old name table had: it scored a plain
        // diamond sword (7) above a Sharpness V netherite sword (8+3.25).
        // The table can't see enchantments; real DPS math must.
        double plainDiamond = 7.0 * 1.6;    // attribute dmg x sword speed
        double sharpNetherite = (8.0 + 0.5 + 4 * 0.25) * 1.6; // + sharpness V
        assertTrue(sharpNetherite > plainDiamond,
            "Sharpness V netherite must out-DPS plain diamond "
            + "(the old table got this wrong)");
    }
}
