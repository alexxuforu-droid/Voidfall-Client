package com.voidclient.ai;

import com.voidclient.VoidClientMod;
import net.minecraft.client.MinecraftClient;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * TickPredictor (Phase 4B-27): Uses PatternLearner.getPredictedTPS() to predict TPS 1 second ahead
 * via moving average, enabling pre-scaling of delays for TPS drops.
 */
public class TickPredictor {

    private static TickPredictor instance;

    private static final int SAMPLE_WINDOW = 20; // 1 second at 20 TPS
    private static final int PREDICTION_HORIZON = 20; // 1 second ahead
    private static final int MAX_HISTORY = 600; // 30 seconds

    // TPS samples (actual measured)
    private final Deque<Integer> tpsSamples = new ArrayDeque<>(MAX_HISTORY);
    private final Deque<Long> tickTimestamps = new ArrayDeque<>(MAX_HISTORY);

    // Predicted TPS values
    private volatile double predictedTPS = 20.0;
    private volatile double predictedTPS1sAhead = 20.0;
    private volatile double tpsTrend = 0.0; // positive = improving
    private volatile boolean tpsDropping = false;
    private volatile int severity = 0; // 0=normal, 1=minor, 2=major, 3=critical

    // Delay scaling factors
    private volatile double delayScale = 1.0;

    private TickPredictor() {}

    public static TickPredictor getInstance() {
        if (instance == null) instance = new TickPredictor();
        return instance;
    }

    /** Called every tick */
    public void tick() {
        var mc = MinecraftClient.getInstance();
        if (mc == null) return;
        var player = mc.player;
        if (player == null) return;

        long now = System.nanoTime();
        tickTimestamps.addLast(now);
        if (tickTimestamps.size() > MAX_HISTORY) tickTimestamps.removeFirst();

        // Calculate current TPS from tick intervals
        if (tickTimestamps.size() >= 2) {
            long last = tickTimestamps.getLast();
            long first = tickTimestamps.getFirst();
            int count = tickTimestamps.size();
            double avgIntervalNs = (last - first) / (double) (count - 1);
            double currentTPS = 1_000_000_000.0 / avgIntervalNs;

            tpsSamples.addLast((int) Math.round(currentTPS));
            if (tpsSamples.size() > MAX_HISTORY) tpsSamples.removeFirst();
        }

        // Update predictions every 5 ticks
        if (tickTimestamps.size() % 5 == 0) {
            updatePredictions();
        }
    }

    private void updatePredictions() {
        if (tpsSamples.size() < 10) {
            predictedTPS = 20.0;
            predictedTPS1sAhead = 20.0;
            return;
        }

        // Exponential moving average for current TPS
        double alpha = 0.3;
        double ema = tpsSamples.getFirst();
        for (int tps : tpsSamples) {
            ema = alpha * tps + (1 - alpha) * ema;
        }
        predictedTPS = ema;

        // Linear trend for 1-second prediction
        if (tpsSamples.size() >= SAMPLE_WINDOW) {
            List<Integer> recent = new ArrayList<>(tpsSamples);
            recent = recent.subList(Math.max(0, recent.size() - SAMPLE_WINDOW), recent.size());

            // Simple linear regression
            int n = recent.size();
            double sumX = 0, sumY = 0, sumXY = 0, sumX2 = 0;
            for (int i = 0; i < n; i++) {
                sumX += i;
                sumY += recent.get(i);
                sumXY += i * recent.get(i);
                sumX2 += i * i;
            }
            double slope = (n * sumXY - sumX * sumY) / (n * sumX2 - sumX * sumX);
            tpsTrend = slope;

            // Predict 1 second (20 ticks) ahead
            predictedTPS1sAhead = predictedTPS + slope * PREDICTION_HORIZON;
            predictedTPS1sAhead = Math.max(1.0, Math.min(20.0, predictedTPS1sAhead));
        } else {
            predictedTPS1sAhead = predictedTPS;
            tpsTrend = 0;
        }

        // Determine severity and delay scaling
        updateSeverityAndScaling();
    }

    private void updateSeverityAndScaling() {
        double tps = predictedTPS1sAhead;

        if (tps >= 18) {
            severity = 0;
            delayScale = 1.0;
            tpsDropping = false;
        } else if (tps >= 14) {
            severity = 1;
            delayScale = 1.3;
            tpsDropping = tpsTrend < -0.1;
        } else if (tps >= 10) {
            severity = 2;
            delayScale = 1.8;
            tpsDropping = true;
        } else {
            severity = 3;
            delayScale = 3.0;
            tpsDropping = true;
        }
    }

    /** Get current predicted TPS (smoothed) */
    public double getPredictedTPS() {
        return predictedTPS;
    }

    /** Get TPS predicted 1 second ahead */
    public double getPredictedTPS1sAhead() {
        return predictedTPS1sAhead;
    }

    /** Get TPS trend (positive = improving) */
    public double getTPSTrend() {
        return tpsTrend;
    }

    /** Is TPS dropping? */
    public boolean isTPSDropping() {
        return tpsDropping;
    }

    /** Get severity level (0-3) */
    public int getSeverity() {
        return severity;
    }

    /** Get delay scale factor for pre-scaling actions */
    public double getDelayScale() {
        return delayScale;
    }

    /** Get recommended base delay for action type */
    public int getScaledDelay(int baseDelay) {
        return (int) Math.round(baseDelay * delayScale);
    }

    /** Should we pre-scale delays now? (TPS dropping + predicted < 16) */
    public boolean shouldPreScale() {
        return tpsDropping && predictedTPS1sAhead < 16.0;
    }

    /** Get human-readable status */
    public String getStatus() {
        return String.format("TPS: %.1f (1s: %.1f, trend: %.2f) | Scale: %.1fx | Severity: %d",
                predictedTPS, predictedTPS1sAhead, tpsTrend, delayScale, severity);
    }

    /** Get recent TPS samples for debugging */
    public List<Integer> getRecentSamples(int count) {
        int take = Math.min(count, tpsSamples.size());
        List<Integer> out = new ArrayList<>(tpsSamples);
        return out.subList(out.size() - take, out.size());
    }

    public void clear() {
        tpsSamples.clear();
        tickTimestamps.clear();
    }

    /** Integration with PatternLearner for validation */
    public double validateAgainstPatternLearner() {
        try {
            double plTPS = PatternLearner.getInstance().getPredictedTPS();
            return Math.abs(predictedTPS - plTPS);
        } catch (Exception e) {
            return -1;
        }
    }
}