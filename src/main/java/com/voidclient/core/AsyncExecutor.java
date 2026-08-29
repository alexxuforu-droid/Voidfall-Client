package com.voidclient.core;

import com.voidclient.VoidClientMod;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;

import java.util.Collection;
import java.util.concurrent.*;
import java.util.function.Supplier;

/**
 * Phase 0.4 — Async Executor
 * ForkJoinPool wrapper for off-thread computation: pathfinding, entity tracking, chunk scanning.
 * Never blocks main thread. Uses daemon threads, proper shutdown.
 */
public final class AsyncExecutor {

    private static AsyncExecutor instance;
    private final ForkJoinPool pool;
    private final ScheduledExecutorService scheduler;
    private volatile boolean shutdown = false;

    private AsyncExecutor() {
        ForkJoinPool.ForkJoinWorkerThreadFactory factory = pool -> {
            Thread t = new Thread(null, () -> {}, "Voidfall-Async-%d".formatted(ThreadLocalRandom.current().nextInt()));
            t.setDaemon(true);
            t.setPriority(Thread.NORM_PRIORITY - 1);
            return new ForkJoinWorkerThread(pool) {
                @Override
                protected void onTermination(Throwable exception) {
                    if (exception != null) VoidClientMod.LOGGER.error("AsyncExecutor thread error", exception);
                }
            };
        };
        this.pool = new ForkJoinPool(
            Math.max(2, Runtime.getRuntime().availableProcessors() - 1),
            factory,
            (t, e) -> VoidClientMod.LOGGER.error("AsyncExecutor thread error", e),
            true
        );
        this.scheduler = Executors.newScheduledThreadPool(2, r -> {
            Thread t = new Thread(r, "Voidfall-Scheduled-%d".formatted(ThreadLocalRandom.current().nextInt()));
            t.setDaemon(true);
            t.setPriority(Thread.NORM_PRIORITY - 1);
            return t;
        });
    }

    public static AsyncExecutor getInstance() {
        if (instance == null) instance = new AsyncExecutor();
        return instance;
    }

    public void execute(Runnable task) {
        if (shutdown) return;
        pool.execute(wrap(task));
    }

    public <T> CompletableFuture<T> submit(Supplier<T> task) {
        if (shutdown) return CompletableFuture.failedFuture(new IllegalStateException("Executor shutdown"));
        return CompletableFuture.supplyAsync(wrap(task), pool);
    }

    public ScheduledFuture<?> schedule(Runnable task, long delay, TimeUnit unit) {
        if (shutdown) return null;
        return scheduler.schedule(wrap(task), delay, unit);
    }

    public ScheduledFuture<?> scheduleAtFixedRate(Runnable task, long initialDelay, long period, TimeUnit unit) {
        if (shutdown) return null;
        return scheduler.scheduleAtFixedRate(wrap(task), initialDelay, period, unit);
    }

    public ScheduledFuture<?> scheduleWithFixedDelay(Runnable task, long initialDelay, long delay, TimeUnit unit) {
        if (shutdown) return null;
        return scheduler.scheduleWithFixedDelay(wrap(task), initialDelay, delay, unit);
    }

    public void runOnMainThread(Runnable task) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null) {
            mc.execute(wrap(task));
        }
    }

    public <T> T runOnMainThreadAndWait(Supplier<T> task, long timeoutMs) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null) return null;
        CompletableFuture<T> future = new CompletableFuture<>();
        mc.execute(() -> {
            try {
                future.complete(task.get());
            } catch (Exception e) {
                future.completeExceptionally(e);
            }
        });
        try {
            return future.get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (Exception e) {
            VoidClientMod.LOGGER.warn("Main thread task timed out or failed", e);
            return null;
        }
    }

    private Runnable wrap(Runnable task) {
        return () -> {
            try {
                task.run();
            } catch (Exception e) {
                VoidClientMod.LOGGER.error("AsyncExecutor task failed", e);
            }
        };
    }

    private <T> Supplier<T> wrap(Supplier<T> task) {
        return () -> {
            try {
                return task.get();
            } catch (Exception e) {
                VoidClientMod.LOGGER.error("AsyncExecutor task failed", e);
                throw new CompletionException(e);
            }
        };
    }

    public <T> CompletableFuture<T> race(java.util.Collection<Supplier<T>> tasks) {
        if (shutdown || tasks.isEmpty()) return CompletableFuture.failedFuture(new IllegalStateException("No tasks or shutdown"));
        CompletableFuture<T> result = new CompletableFuture<>();
        for (Supplier<T> task : tasks) {
            submit(() -> {
                T value = task.get();
                if (result.complete(value)) return value;
                return null;
            });
        }
        return result;
    }

    public CompletableFuture<Collection<BlockPos>> scanChunk(ChunkScanTask task) {
        return submit(task::scan);
    }

    public void shutdown() {
        if (shutdown) return;
        shutdown = true;
        pool.shutdown();
        scheduler.shutdown();
        try {
            if (!pool.awaitTermination(5, TimeUnit.SECONDS)) {
                pool.shutdownNow();
            }
            if (!scheduler.awaitTermination(2, TimeUnit.SECONDS)) {
                scheduler.shutdownNow();
            }
        } catch (InterruptedException e) {
            pool.shutdownNow();
            scheduler.shutdownNow();
            Thread.currentThread().interrupt();
        }
        VoidClientMod.LOGGER.info("AsyncExecutor shutdown complete");
    }

    public boolean isShutdown() { return shutdown; }
    public int getPoolSize() { return pool.getPoolSize(); }
    public int getActiveThreadCount() { return pool.getActiveThreadCount(); }
    public long getQueuedTaskCount() { return pool.getQueuedTaskCount(); }

    public interface ChunkScanTask {
        Collection<BlockPos> scan();
    }
}