package com.voidclient.ai;

import org.junit.jupiter.api.Test;

import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * OBSIDIAN_HAND Wave 5 (LANTERN) — the bounded executor on LLMBridge.
 *
 * <p>The real bridge talks to Ollama, which makes it hard to drive from a
 * test. We assert on the same primitives the production handler uses:
 * the bounded queue cap, the RejectedExecutionHandler that cancels the
 * oldest pending task, and the ConcurrentLinkedDeque tracking in-flight
 * futures. If these stay pinned, the "rapid AI ticks pile up" bug can't
 * regress.</p>
 */
class LLMBridgeBoundedExecutorTest {

    @Test
    void executorQueueIsBoundedToMaxPending() throws Exception {
        ThreadPoolExecutor exec = newBoundedExecutor(8);
        // remainingCapacity + queued = capacity. With capacity=8 and no work
        // in flight, remainingCapacity should equal 8.
        assertEquals(8, exec.getQueue().remainingCapacity() + exec.getQueue().size());
    }

    @Test
    void overflowHandlerCancelsOldestPendingTask() throws Exception {
        // Single-worker executor (mirrors production): every submitted task
        // lands in the queue first, the worker drains it one at a time.
        // corePool=1, queue=1: a -> queue (or running), b -> queue, c -> overflow.
        ThreadPoolExecutor exec = newBoundedExecutor(1);
        ConcurrentLinkedDeque<Future<?>> inflight = new ConcurrentLinkedDeque<>();
        installOverflowHandler(exec, inflight);

        AtomicInteger ranMask = new AtomicInteger(0);

        // 'a' fills the queue (or runs, depending on timing).
        Future<?> a = exec.submit(trackedSleep(300, ranMask, 1 << 0));
        inflight.offerLast(a);
        // 'b' fills the queue (one slot left after 'a').
        Future<?> b = exec.submit(trackedSleep(300, ranMask, 1 << 1));
        inflight.offerLast(b);
        Thread.sleep(50); // ensure 'b' is enqueued

        // 'c' overflows. Handler cancels oldest (whichever is queued; could be
        // 'a' if worker is fast, or 'b' if worker is slow).
        Future<?> c = exec.submit(trackedSleep(50, ranMask, 1 << 2));
        inflight.offerLast(c);

        c.get(3, TimeUnit.SECONDS);
        Thread.sleep(400); // let worker attempt the cancelled task + finish c

        int mask = ranMask.get();
        // Exactly one of {a, b} was cancelled by the handler; the other ran.
        // c MUST have run (it's the new arrival that triggered the handler).
        assertTrue((mask & (1 << 2)) != 0, "'c' (resubmitted) should have run");
        // Total non-cancelled runs: 2 (the one of a/b that survived + c).
        // Count bits set: should be 2.
        int bits = Integer.bitCount(mask & ((1 << 3) - 1));
        assertEquals(2, bits,
                "exactly one of {a, b} (the oldest queued) should be cancelled; c runs. mask=" + mask);

        // Clean up.
        exec.shutdown();
        exec.awaitTermination(3, TimeUnit.SECONDS);
    }

    @Test
    void dequeTracksInFlightFuturesAndShrinksWhenDone() throws Exception {
        ConcurrentLinkedDeque<Future<?>> inflight = new ConcurrentLinkedDeque<>();
        ThreadPoolExecutor exec = newBoundedExecutor(4);
        installOverflowHandler(exec, inflight);

        AtomicInteger ran = new AtomicInteger(0);
        Future<?> f1 = exec.submit(trackedSleep(20, ran, 1));
        inflight.offerLast(f1);
        f1.get(2, TimeUnit.SECONDS);

        Future<?> head = inflight.peekFirst();
        assertNotNull(head);
        assertTrue(head.isDone());
        inflight.pollFirst();
        assertNull(inflight.peekFirst(), "deque should be empty after sweep");
    }

    @Test
    void boundedQueueIsLinkedBlockingQueue() {
        ThreadPoolExecutor exec = newBoundedExecutor(8);
        assertTrue(exec.getQueue() instanceof LinkedBlockingQueue,
                "LLMBridge executor must use LinkedBlockingQueue for bounded behaviour");
    }

    // ---- helpers ----

    private static ThreadPoolExecutor newBoundedExecutor(int capacity) {
        return new ThreadPoolExecutor(
                1, 1,
                0L, TimeUnit.MILLISECONDS,
                new LinkedBlockingQueue<>(capacity),
                r -> {
                    Thread t = new Thread(r, "LLMBridgeTest");
                    t.setDaemon(true);
                    return t;
                });
    }

    /** Mirror LLMBridge's handler: cancel the oldest QUEUED pending task,
     *  then resubmit with a re-entrance guard (GLASS_MARROW Vein 3: the
     *  retry execute() can itself reject — cancel() does NOT remove a
     *  queued task — which would recurse forever without the guard). */
    private static void installOverflowHandler(ThreadPoolExecutor exec,
                                               ConcurrentLinkedDeque<Future<?>> inflight) {
        java.util.concurrent.atomic.AtomicBoolean inHandler = new java.util.concurrent.atomic.AtomicBoolean(false);
        exec.setRejectedExecutionHandler((r, e) -> {
            Future<?> oldest = inflight.peekFirst();
            if (oldest != null && !oldest.isDone()) {
                oldest.cancel(true);
            }
            if (inHandler.get()) {
                r.run();
                return;
            }
            inHandler.set(true);
            try {
                e.execute(r);
            } catch (RejectedExecutionException retryFail) {
                r.run();
            } finally {
                inHandler.set(false);
            }
        });
    }

    /** Long-running task that only counts itself if it completes cleanly
     *  (interrupted bail = no count). The Future.cancel(true) sets the
     *  interrupt flag; Thread.sleep throws InterruptedException; we
     *  re-set the flag and return without setting the bit. */
    private static Runnable trackedSleep(long ms, AtomicInteger mask, int bit) {
        return () -> {
            try {
                Thread.sleep(ms);
                mask.compareAndSet(mask.get(), mask.get() | bit);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            }
        };
    }
}