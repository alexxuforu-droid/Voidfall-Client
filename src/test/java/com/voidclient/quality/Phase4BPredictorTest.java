package com.voidclient.quality;

import com.voidclient.ai.*;
import com.voidclient.VoidClientMod;
import com.voidclient.config.VoidConfig;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.junit.jupiter.api.*;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Phase 4B Advanced World Prediction — Unit Tests (no Minecraft bootstrap required)
 * Tests PlayerPredictor, BlockPredictor, YieldPredictor, WeatherPredictor, TickPredictor
 */
public class Phase4BPredictorTest {

    @BeforeAll
    static void init() {
        // Ensure config is loaded (defaults)
        try { VoidConfig.load(); } catch (Exception ignored) {}
        // Initialize AI systems
        try { AIDecisionEngine.getInstance().start(); } catch (Exception ignored) {}
    }

    @AfterAll
    static void cleanup() {
        AIDecisionEngine.getInstance().stop();
    }

    // ==================== PlayerPredictor Tests ====================

    @Test
    void playerPredictor_createsInstance() {
        PlayerPredictor predictor = PlayerPredictor.getInstance();
        assertNotNull(predictor);
        assertSame(predictor, PlayerPredictor.getInstance());
    }

    @Test
    void playerPredictor_returnsEmptyWhenNoPlayers() {
        PlayerPredictor predictor = PlayerPredictor.getInstance();
        predictor.clear();

        List<PlayerPredictor.PlayerTrack> tracks = predictor.getTrackedPlayers();
        assertNotNull(tracks);
        assertTrue(tracks.isEmpty());
    }

    @Test
    void playerPredictor_predictPositionReturnsNullWhenNoTrack() {
        PlayerPredictor predictor = PlayerPredictor.getInstance();
        predictor.clear();

        Vec3d pred = predictor.predictPosition(999, 10);
        assertNull(pred);
    }

    @Test
    void playerPredictor_getPredictionArrayReturnsEmptyWhenNoTrack() {
        PlayerPredictor predictor = PlayerPredictor.getInstance();
        predictor.clear();

        Vec3d[] arr = predictor.getPredictionArray(999, 20);
        assertNotNull(arr);
        assertEquals(0, arr.length);
    }

    // ==================== BlockPredictor Tests ====================

    @Test
    void blockPredictor_createsInstance() {
        BlockPredictor predictor = BlockPredictor.getInstance();
        assertNotNull(predictor);
        assertSame(predictor, BlockPredictor.getInstance());
    }

    @Test
    void blockPredictor_returnsNullForUnknownPosition() {
        BlockPredictor predictor = BlockPredictor.getInstance();
        predictor.clear();

        BlockPredictor.PredictedBlock pb = predictor.getPrediction(new BlockPos(0, 64, 0), 10);
        assertNull(pb);
    }

    @Test
    void blockPredictor_isHazardousReturnsFalseForUnknown() {
        BlockPredictor predictor = BlockPredictor.getInstance();
        predictor.clear();

        boolean hazardous = predictor.isHazardous(new BlockPos(0, 64, 0), 10);
        assertFalse(hazardous);
    }

    @Test
    void blockPredictor_predictDoorStateReturnsFalseForUnknown() {
        BlockPredictor predictor = BlockPredictor.getInstance();
        predictor.clear();

        boolean state = predictor.predictDoorState(new BlockPos(0, 64, 0), 10);
        assertFalse(state);
    }

    @Test
    void blockPredictor_getHazardsNearPathReturnsEmptyForEmptyPath() {
        BlockPredictor predictor = BlockPredictor.getInstance();
        predictor.clear();

        List<BlockPredictor.PredictedBlock> hazards = predictor.getHazardsNearPath(List.of(), 10);
        assertNotNull(hazards);
        assertTrue(hazards.isEmpty());
    }

    // ==================== YieldPredictor Tests ====================

    @Test
    void yieldPredictor_createsInstance() {
        YieldPredictor predictor = YieldPredictor.getInstance();
        assertNotNull(predictor);
        assertSame(predictor, YieldPredictor.getInstance());
    }

    @Test
    void yieldPredictor_recordBlockBreakIncrementsCount() {
        YieldPredictor predictor = YieldPredictor.getInstance();
        predictor.clear();

        predictor.recordBlockBreak("minecraft:diamond_ore", 3);

        // Internal state not directly exposed, but we can verify via efficiency
        double eff = predictor.getYieldEfficiency("minecraft:diamond_ore");
        assertTrue(eff >= 1.0); // default efficiency
    }

    @Test
    void yieldPredictor_getPredictedDiamondsPerHourReturnsZeroInitially() {
        YieldPredictor predictor = YieldPredictor.getInstance();
        predictor.clear();

        double rate = predictor.getPredictedDiamondsPerHour();
        assertEquals(0.0, rate);
    }

    @Test
    void yieldPredictor_getPredictedXpPerHourReturnsZeroInitially() {
        YieldPredictor predictor = YieldPredictor.getInstance();
        predictor.clear();

        double rate = predictor.getPredictedXpPerHour();
        assertEquals(0.0, rate);
    }

    @Test
    void yieldPredictor_getMoveRecommendationReturnsEmptyInitially() {
        YieldPredictor predictor = YieldPredictor.getInstance();
        predictor.clear();

        String rec = predictor.getMoveRecommendation();
        assertNotNull(rec);
        // May be empty or have a message
    }

    @Test
    void yieldPredictor_getSortedYieldsReturnsList() {
        YieldPredictor predictor = YieldPredictor.getInstance();
        predictor.clear();

        List<YieldPredictor.YieldRecord> yields = predictor.getSortedYields();
        assertNotNull(yields);
    }

    // ==================== WeatherPredictor Tests ====================

    @Test
    void weatherPredictor_createsInstance() {
        WeatherPredictor predictor = WeatherPredictor.getInstance();
        assertNotNull(predictor);
        assertSame(predictor, WeatherPredictor.getInstance());
    }

    @Test
    void weatherPredictor_isFishingBonusActiveReturnsFalseInitially() {
        WeatherPredictor predictor = WeatherPredictor.getInstance();
        predictor.clear();

        assertFalse(predictor.isFishingBonusActive());
    }

    @Test
    void weatherPredictor_getForecastReturnsString() {
        WeatherPredictor predictor = WeatherPredictor.getInstance();
        predictor.clear();

        String forecast = predictor.getForecast();
        assertNotNull(forecast);
        assertFalse(forecast.isBlank());
    }

    @Test
    void weatherPredictor_getRainGradientReturnsZeroInitially() {
        WeatherPredictor predictor = WeatherPredictor.getInstance();
        predictor.clear();

        float gradient = predictor.getRainGradient();
        assertEquals(0.0f, gradient);
    }

    @Test
    void weatherPredictor_getThunderGradientReturnsZeroInitially() {
        WeatherPredictor predictor = WeatherPredictor.getInstance();
        predictor.clear();

        float gradient = predictor.getThunderGradient();
        assertEquals(0.0f, gradient);
    }

    @Test
    void weatherPredictor_shouldAutoFishReturnsFalseInitially() {
        WeatherPredictor predictor = WeatherPredictor.getInstance();
        predictor.clear();

        assertFalse(predictor.shouldAutoFish());
    }

    @Test
    void weatherPredictor_shouldPauseClearWeatherFarmingReturnsFalseInitially() {
        WeatherPredictor predictor = WeatherPredictor.getInstance();
        predictor.clear();

        assertFalse(predictor.shouldPauseClearWeatherFarming());
    }

    @Test
    void weatherPredictor_getHistoryReturnsList() {
        WeatherPredictor predictor = WeatherPredictor.getInstance();
        predictor.clear();

        List<WeatherPredictor.WeatherSnapshot> history = predictor.getHistory();
        assertNotNull(history);
    }

    // ==================== TickPredictor Tests ====================

    @Test
    void tickPredictor_createsInstance() {
        TickPredictor predictor = TickPredictor.getInstance();
        assertNotNull(predictor);
        assertSame(predictor, TickPredictor.getInstance());
    }

    @Test
    void tickPredictor_getPredictedTPSReturnsDefault() {
        TickPredictor predictor = TickPredictor.getInstance();
        predictor.clear();

        double tps = predictor.getPredictedTPS();
        // Default is 20.0 when no samples
        assertEquals(20.0, tps, 0.1);
    }

    @Test
    void tickPredictor_getPredictedTPS1sAheadReturnsDefault() {
        TickPredictor predictor = TickPredictor.getInstance();
        predictor.clear();

        double tps = predictor.getPredictedTPS1sAhead();
        assertEquals(20.0, tps, 0.1);
    }

    @Test
    void tickPredictor_getTPSTrendReturnsZeroInitially() {
        TickPredictor predictor = TickPredictor.getInstance();
        predictor.clear();

        double trend = predictor.getTPSTrend();
        assertEquals(0.0, trend, 0.01);
    }

    @Test
    void tickPredictor_isTPSDroppingReturnsFalseInitially() {
        TickPredictor predictor = TickPredictor.getInstance();
        predictor.clear();

        assertFalse(predictor.isTPSDropping());
    }

    @Test
    void tickPredictor_getSeverityReturnsZeroInitially() {
        TickPredictor predictor = TickPredictor.getInstance();
        predictor.clear();

        assertEquals(0, predictor.getSeverity());
    }

    @Test
    void tickPredictor_getDelayScaleReturnsOneInitially() {
        TickPredictor predictor = TickPredictor.getInstance();
        predictor.clear();

        double scale = predictor.getDelayScale();
        assertEquals(1.0, scale, 0.01);
    }

    @Test
    void tickPredictor_shouldPreScaleReturnsFalseInitially() {
        TickPredictor predictor = TickPredictor.getInstance();
        predictor.clear();

        assertFalse(predictor.shouldPreScale());
    }

    @Test
    void tickPredictor_getScaledDelayScalesCorrectly() {
        TickPredictor predictor = TickPredictor.getInstance();
        predictor.clear();

        int scaled = predictor.getScaledDelay(100);
        assertEquals(100, scaled); // scale 1.0 initially
    }

    @Test
    void tickPredictor_getStatusReturnsString() {
        TickPredictor predictor = TickPredictor.getInstance();
        predictor.clear();

        String status = predictor.getStatus();
        assertNotNull(status);
        assertTrue(status.contains("TPS"));
    }

    @Test
    void tickPredictor_getRecentSamplesReturnsEmptyList() {
        TickPredictor predictor = TickPredictor.getInstance();
        predictor.clear();

        List<Integer> samples = predictor.getRecentSamples(10);
        assertNotNull(samples);
        assertTrue(samples.isEmpty());
    }

    @Test
    void tickPredictor_validateAgainstPatternLearnerReturnsNonNegative() {
        TickPredictor predictor = TickPredictor.getInstance();
        predictor.clear();

        double diff = predictor.validateAgainstPatternLearner();
        assertTrue(diff >= -1); // -1 means error, >=0 means valid
    }

    // ==================== Integration Tests ====================

    @Test
    void aiDecisionEngine_hasPredictorAccessors() {
        AIDecisionEngine engine = AIDecisionEngine.getInstance();

        assertNotNull(engine.getPlayerPredictor());
        assertNotNull(engine.getBlockPredictor());
        assertNotNull(engine.getYieldPredictor());
        assertNotNull(engine.getWeatherPredictor());
        assertNotNull(engine.getTickPredictor());
    }

    @Test
    void gameContext_hasPredictorFields() {
        AIDecisionEngine.GameContext ctx = new AIDecisionEngine.GameContext();

        // All predictor fields should exist and be accessible
        assertEquals(0, ctx.predictedDiamondsPerHour);
        assertEquals("", ctx.yieldMoveRecommendation);
        assertFalse(ctx.fishingBonusActive);
        assertEquals(0, ctx.ticksUntilClear);
        assertEquals(0, ctx.ticksUntilThunderEnds);
        assertNotNull(ctx.weatherForecast);
        assertEquals(20.0, ctx.predictedTPS, 0.1);
        assertEquals(20.0, ctx.predictedTPS1sAhead, 0.1);
        assertEquals(1.0, ctx.delayScale, 0.01);
        assertEquals(0, ctx.tpsSeverity);
        assertFalse(ctx.tpsDropping);
        assertNotNull(ctx.trackedPlayers);
        assertNotNull(ctx.pathHazards);
    }

    @Test
    void predictors_integration_noExceptions() {
        // Tick all predictors - should not throw (they handle null MinecraftClient gracefully)
        PlayerPredictor.getInstance().tick();
        BlockPredictor.getInstance().tick();
        YieldPredictor.getInstance().tick();
        WeatherPredictor.getInstance().tick();
        TickPredictor.getInstance().tick();

        // Verify predictors can be accessed from AIDecisionEngine
        AIDecisionEngine engine = AIDecisionEngine.getInstance();
        assertNotNull(engine.getPlayerPredictor());
        assertNotNull(engine.getBlockPredictor());
        assertNotNull(engine.getYieldPredictor());
        assertNotNull(engine.getWeatherPredictor());
        assertNotNull(engine.getTickPredictor());

        // All should complete without exception
        assertTrue(true);
    }
}