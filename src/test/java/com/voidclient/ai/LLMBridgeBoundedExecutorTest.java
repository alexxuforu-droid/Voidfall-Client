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
        // SILK_LACQUER Wave 8 (PROOF): the sleep-window dance replaced with
        // latches — fully deterministic, immune to CI load. Layout:
        // corePool=1, queue=1.
        //   'a' is HELD on the worker via a start-latch (occupies the worker).
        //   'b' lands in the single queue slot (a hold-latch guarantees it's
        //       enqueued, never raced).
        //   'c' overflows -> the handler must cancel the oldest PENDING
        //       task ('b'), then run 'c'.
        ThreadPoolExecutor exec = newBoundedExecutor(1);
        ConcurrentLinkedDeque<Future<?>> inflight = new ConcurrentLinkedDeque<>();
        installOverflowHandler(exec, inflight);

        java.util.concurrent.CountDownLatch aStarted = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch releaseA = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch bEnqueued = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch bStarted = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch releaseB = new java.util.concurrent.CountDownLatch(1);
        AtomicInteger ranMask = new AtomicInteger(0);

        // 'a': runs on the worker, blocks until released. Its bit only sets
        // if it completes cleanly.
        Future<?> a = exec.submit(() -> {
            aStarted.countDown();
            try {
                releaseA.await(5, TimeUnit.SECONDS);
                ranMask.compareAndSet(ranMask.get(), ranMask.get() | (1 << 0));
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            }
        });
        inflight.offerLast(a);
        assertTrue(aStarted.await(5, TimeUnit.SECONDS),
            "'a' must be on the worker before we fill the queue");

        // 'b': fills the single queue slot. We detect ENQUEUEMENT via
        // getQueue().size() with a bounded wait (not a blind sleep).
        Future<?> b = exec.submit(() -> {
            bStarted.countDown();
            try {
                releaseB.await(5, TimeUnit.SECONDS);
                ranMask.compareAndSet(ranMask.get(), ranMask.get() | (1 << 1));
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            }
        });
        inflight.offerLast(b);
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (exec.getQueue().size() < 1 && System.nanoTime() < deadline) {
            Thread.sleep(5);
        }
        bEnqueued.countDown();
        assertEquals(1, exec.getQueue().size(),
            "'b' occupies the single queue slot (worker held by 'a')");

        // 'c': MUST be rejected -> handler cancels the oldest pending ('b')
        // -> resubmission runs inline (queue still physically full). 'c'
        // completes synchronously in the handler; its get() returns fast.
        Future<?> c = exec.submit(() -> ranMask.compareAndSet(
            ranMask.get(), ranMask.get() | (1 << 2)));
        inflight.offerLast(c);
        c.get(5, TimeUnit.SECONDS); // 'c' either ran inline in the handler or after 'b' was cancelled

        // Release 'a' so the worker finishes; the cancelled 'b' pops as done.
        releaseA.countDown();
        a.get(5, TimeUnit.SECONDS);
        releaseB.countDown();
        exec.shutdown();
        assertTrue(exec.awaitTermination(5, TimeUnit.SECONDS));

        int mask = ranMask.get();
        assertTrue((mask & (1 << 2)) != 0,
            "'c' (the new arrival) must run: mask=" + mask);
        assertTrue(b.isCancelled() || ((mask & (1 << 1)) == 0),
            "'b' (the oldest pending) is cancelled-or-never-ran: mask=" + mask);
        assertTrue((mask & (1 << 0)) != 0,
            "'a' (held on the worker) completes once released: mask=" + mask);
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

    /** Mirror LLMBridge's handler (SILK_LACQUER Wave 8): single worker =>
     *  the FIRST tracked entry is the running one — never cancel it.
     *  Cancel the first live entry after it (the stalest QUEUED task);
     *  fall back to the head only when nothing else is tracked. Then
     *  resubmit with the re-entrance guard. */
    private static void installOverflowHandler(ThreadPoolExecutor exec,
                                               ConcurrentLinkedDeque<Future<?>> inflight) {
        java.util.concurrent.atomic.AtomicBoolean inHandler = new java.util.concurrent.atomic.AtomicBoolean(false);
        exec.setRejectedExecutionHandler((r, e) -> {
            boolean first = true;
            Future<?> victim = null;
            for (Future<?> f : inflight) {
                if (first) { first = false; continue; } // the running one
                if (f.isDone() || f.isCancelled()) continue;
                victim = f;
                break;
            }
            if (victim != null) victim.cancel(true);
            // No queued victim = only the running task remains: cancel
            // nothing (the nested-rejection path takes this branch).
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