package com.vishal.taskforge.worker;

import com.vishal.taskforge.model.Job;
import com.vishal.taskforge.model.JobStatus;
import com.vishal.taskforge.model.Metrics;
import com.vishal.taskforge.model.MetricsRegistry;
import com.vishal.taskforge.resource.ResourceManager;
import com.vishal.taskforge.scheduler.Scheduler;
import com.vishal.taskforge.service.JobHistoryService;
import org.springframework.context.SmartLifecycle;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Manages a pool of workers that pull jobs from a {@link Scheduler} and run
 * them. The pool can be backed by platform threads or Java 21 virtual
 * threads.
 *
 * <p>Workers enforce job timeouts (per-job duration + tolerance), acquire
 * shared resources through the {@link ResourceManager} before running, support
 * cancellation of in-flight jobs, and record completed jobs to history plus
 * per-algorithm metrics.
 *
 * <p>Implements {@link SmartLifecycle} so Spring starts the worker threads on
 * application boot and shuts them down on context close. Direct calls to
 * {@link #start()} (as in unit tests) remain supported and are idempotent.
 */
public class WorkerPool implements SmartLifecycle {

    private volatile boolean lifecycleRunning = false;

    private final Scheduler scheduler;
    private final ResourceManager resourceManager;
    private final JobHistoryService historyService;
    private final MetricsRegistry metricsRegistry;
    private final String algorithm;
    private final int poolSize;
    private final boolean virtualThreads;
    private final long timeoutToleranceMs = 2_000;

    private ExecutorService executor;
    private final Map<String, CompletableFuture<Void>> running = new ConcurrentHashMap<>();
    private final Map<String, CompletableFuture<Void>> jobFutures = new ConcurrentHashMap<>();
    private final Map<String, Job> jobs = new ConcurrentHashMap<>();
    private final AtomicInteger activeCount = new AtomicInteger(0);
    private volatile boolean shutdown = false;

    public WorkerPool(Scheduler scheduler, ResourceManager resourceManager,
                      JobHistoryService historyService, MetricsRegistry metricsRegistry,
                      String algorithm, int poolSize, boolean virtualThreads) {
        this.scheduler = scheduler;
        this.resourceManager = resourceManager;
        this.historyService = historyService;
        this.metricsRegistry = metricsRegistry;
        this.algorithm = algorithm;
        this.poolSize = poolSize;
        this.virtualThreads = virtualThreads;
    }

    public synchronized void start() {
        if (executor != null) {
            return; // already started (idempotent: SmartLifecycle + tests may both call it)
        }
        if (virtualThreads) {
            executor = Executors.newVirtualThreadPerTaskExecutor();
        } else {
            executor = Executors.newFixedThreadPool(poolSize);
        }
        for (int i = 0; i < poolSize; i++) {
            executor.submit(this::workerLoop);
        }
        lifecycleRunning = true;
    }

    // ---- SmartLifecycle -------------------------------------------------

    @Override
    public void stop() {
        shutdown();
    }

    @Override
    public boolean isRunning() {
        return lifecycleRunning;
    }

    private void workerLoop() {
        while (!shutdown || scheduler.queueSize() > 0) {
            Optional<Job> next = scheduler.next();
            if (next.isEmpty()) {
                // No work available; pause briefly then retry.
                sleepQuietly(50);
                continue;
            }
            Job job = next.get();
            if (job.getStatus() == JobStatus.CANCELLED) {
                continue;
            }
            activeCount.incrementAndGet();
            jobs.put(job.getId(), job);
            try {
                runJob(job);
            } finally {
                activeCount.decrementAndGet();
            }
        }
    }

    private void runJob(Job job) {
        job.start();

        // Acquire the requested resource (may block / deadlock-detect).
        String resource = job.getResource();
        boolean acquired = resource.isEmpty()
                || resourceManager.acquire(job.getId(), resource, job.getDurationMs());

        if (!acquired) {
            // Check for deadlock: if a cycle is detected in the wait-for graph,
            // fail the youngest job in the cycle with a clear status and message.
            // Otherwise, fail the job that timed out acquiring the resource.
            if (resourceManager.detectDeadlock()) {
                // Find and fail the youngest job in the deadlock cycle.
                // The youngest is the one with the highest acquisition order (last acquired).
                String youngestJobId = findYoungestInDeadlockCycle();
                if (youngestJobId != null) {
                    Job youngestJob = jobs.get(youngestJobId);
                    if (youngestJob != null && youngestJob.getStatus() == JobStatus.RUNNING) {
                        youngestJob.fail();
                    }
                }
                // Also fail the original job that triggered the timeout
                if (job.getStatus() == JobStatus.RUNNING) {
                    job.fail();
                }
            } else {
                if (job.getStatus() == JobStatus.RUNNING) {
                    job.fail();
                }
            }
            record(job);
            return;
        }

        long timeoutMs = job.getDurationMs() + timeoutToleranceMs;

        // Run the job body on a thread. Worker threads block on
        // future.get() below, so submitting the async task to this same executor
        // would deadlock: no thread would be left to run it.
        CompletableFuture<Void> future = CompletableFuture.runAsync(() -> {
            try {
                Thread.sleep(job.getDurationMs());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return; // timeout/cancel handler on the worker thread sets the status
            }
            if (job.getStatus() == JobStatus.RUNNING) {
                job.complete();
            }
        });

        running.put(job.getId(), future);

        try {
            future.get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (java.util.concurrent.TimeoutException e) {
            future.cancel(true);
            if (job.getStatus() == JobStatus.RUNNING) {
                job.fail();
            }
        } catch (Exception e) {
            if (job.getStatus() == JobStatus.RUNNING) {
                job.fail();
            }
        } finally {
            running.remove(job.getId());
            // Record metrics/history BEFORE completing the tracker: anyone
            // awaiting the future (benchmark, tests) must observe the final
            // metrics state when it fires.
            record(job);
            CompletableFuture<Void> f = jobFutures.remove(job.getId());
            if (f != null && !f.isDone()) {
                f.complete(null);
            }
            if (!resource.isEmpty()) {
                resourceManager.release(job.getId(), resource);
            }
        }
    }

    private void record(Job job) {
        // Persist history and update live metrics (best-effort; never fail a job run).
        try {
            historyService.record(job, algorithm);
        } catch (Exception ignored) {
        }
        try {
            Metrics metrics = metricsRegistry.getOrCreate(algorithm);
            if (job.getStatus() == JobStatus.COMPLETED) {
                metrics.recordCompletion(job);
            } else if (job.getStatus() == JobStatus.FAILED) {
                metrics.recordFailure();
            }
            metrics.recordSubmission();
        } catch (Exception ignored) {
        }
    }

    /** Submit a job for execution and return a future that completes when the job finishes. */
    public CompletableFuture<Void> submit(Job job) {
        CompletableFuture<Void> tracker = new CompletableFuture<>();
        // Register the tracker BEFORE queueing: a worker could otherwise pick
        // the job up and finish it before the put below, completing nothing.
        jobFutures.put(job.getId(), tracker);
        running.put(job.getId(), tracker);
        scheduler.submit(job);
        return tracker;
    }

    public void cancel(String jobId) {
        Job job = jobs.get(jobId);
        if (job != null && job.getStatus() == JobStatus.RUNNING) {
            job.cancel();
        }
        // Remove from scheduler queue if the job is queued
        scheduler.remove(jobId);
        CompletableFuture<Void> f = running.remove(jobId);
        if (f != null) {
            f.cancel(true);
        }
        CompletableFuture<Void> tracker = jobFutures.remove(jobId);
        if (tracker != null && !tracker.isDone()) {
            tracker.complete(null);
        }
    }

    public int getActiveCount() {
        return activeCount.get();
    }

    public int getQueueSize() {
        return scheduler.queueSize();
    }

    public synchronized void shutdown() {
        shutdown = true;
        lifecycleRunning = false;
        if (executor != null) {
            executor.shutdownNow();
            try {
                executor.awaitTermination(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            executor = null;
        }
    }

    private void sleepQuietly(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    /**
     * Find the youngest job in the deadlock cycle.
     * The youngest is the one with the highest acquisition order (last acquired resource holder).
     * We scan the holder and waiter maps from ResourceManager to identify cycles and pick the youngest job.
     */
    private String findYoungestInDeadlockCycle() {
        // Scan the holder/waiter maps to find jobs involved in cycles.
        // The youngest job in a cycle is the one with the highest acquisition order.
        String youngestJobId = null;
        long youngestOrder = -1;

        // Use ResourceManager's public methods to access holder/waiter and acquisition orders
        // (no direct stateLock access needed - use getAcquisitionOrder, getHolder, getWaiter)
        for (Map.Entry<String, String> entry : resourceManager.getWaiter().entrySet()) {
            String jobId = entry.getKey();
            long order = resourceManager.getAcquisitionOrder(jobId);
            if (order > youngestOrder) {
                youngestOrder = order;
                youngestJobId = jobId;
            }
        }
        // Also check all held resources' holders
        for (Map.Entry<String, String> entry : resourceManager.getHolder().entrySet()) {
            String jobId = entry.getValue();
            if (jobId != null) {
                long order = resourceManager.getAcquisitionOrder(jobId);
                if (order > youngestOrder) {
                    youngestOrder = order;
                    youngestJobId = jobId;
                }
            }
        }

        return youngestJobId;
    }
}