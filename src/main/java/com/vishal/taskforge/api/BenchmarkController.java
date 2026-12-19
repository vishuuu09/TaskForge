package com.vishal.taskforge.api;

import com.vishal.taskforge.model.Job;
import com.vishal.taskforge.model.Metrics;
import com.vishal.taskforge.model.MetricsRegistry;
import com.vishal.taskforge.resource.ResourceManager;
import com.vishal.taskforge.scheduler.FcfsScheduler;
import com.vishal.taskforge.scheduler.PriorityAgingScheduler;
import com.vishal.taskforge.scheduler.RoundRobinScheduler;
import com.vishal.taskforge.scheduler.Scheduler;
import com.vishal.taskforge.scheduler.SjfScheduler;
import com.vishal.taskforge.service.JobHistoryService;
import com.vishal.taskforge.worker.WorkerPool;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Benchmark endpoint: runs the same workload under each scheduling algorithm
 * and returns a comparison table of waiting time, turnaround time, and
 * throughput.
 *
 * <p>Each algorithm runs in an <em>isolated</em> temporary {@link WorkerPool}
 * wired to a fresh scheduler instance, its own metrics registry, and the
 * shared history service — so algorithms are measured independently of (and
 * without disturbing) the live pool that serves {@code POST /jobs}. The same
 * random seed is used for every algorithm, so all four see identical job
 * durations and priorities: the comparison is apples-to-apples.
 */
@RestController
@RequestMapping("/benchmark")
public class BenchmarkController {

    private final ResourceManager resourceManager;
    private final JobHistoryService historyService;
    private final int poolSize;
    private final boolean virtualThreads;

    public BenchmarkController(ResourceManager resourceManager,
                               JobHistoryService historyService,
                               com.vishal.taskforge.config.SchedulerConfig.SchedulerProperties props) {
        this.resourceManager = resourceManager;
        this.historyService = historyService;
        this.poolSize = props.getPoolSize();
        this.virtualThreads = props.isVirtualThreads();
    }

    public record Workload(int jobCount, int minDurationMs, int maxDurationMs) {}

    @PostMapping
    public ResponseEntity<Map<String, Object>> run(@RequestBody Workload workload) {
        if (workload.jobCount() <= 0) {
            return ResponseEntity.badRequest().body(Map.of("error", "jobCount must be positive"));
        }
        if (workload.minDurationMs() < 0 || workload.maxDurationMs() < workload.minDurationMs()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "maxDurationMs must be >= minDurationMs >= 0"));
        }
        Map<String, Object> results = new LinkedHashMap<>();
        long t0 = System.currentTimeMillis();

        for (String algo : new String[]{"fcfs", "sjf", "priority", "round-robin"}) {
            results.put(algo, runAlgorithm(algo, workload));
        }

        long totalMs = System.currentTimeMillis() - t0;
        results.put("totalElapsedMs", totalMs);
        results.put("workload", workload);
        return ResponseEntity.ok(results);
    }

    private Map<String, Object> runAlgorithm(String algo, Workload workload) {
        MetricsRegistry metricsRegistry = new MetricsRegistry();
        // Fresh scheduler + isolated pool for this algorithm only; the live
        // pool never sees these jobs.
        WorkerPool pool = new WorkerPool(newScheduler(algo), resourceManager, historyService,
                metricsRegistry, algo, poolSize, virtualThreads);
        pool.start();
        try {
            return runWorkload(algo, metricsRegistry, pool, workload);
        } finally {
            pool.shutdown();
        }
    }

    private static Scheduler newScheduler(String algo) {
        return switch (algo) {
            case "fcfs" -> new FcfsScheduler();
            case "sjf" -> new SjfScheduler();
            case "priority" -> new PriorityAgingScheduler();
            case "round-robin" -> new RoundRobinScheduler(100);
            default -> throw new IllegalArgumentException("Unknown algorithm: " + algo);
        };
    }

    private Map<String, Object> runWorkload(String algo, MetricsRegistry metricsRegistry,
                                            WorkerPool pool, Workload workload) {
        long seed = 42; // identical job stream for every algorithm
        Random random = new Random(seed);

        // Submit all jobs, then wait for every future to complete.
        long submitStart = System.currentTimeMillis();
        CountDownLatch allDone = new CountDownLatch(workload.jobCount());
        for (int i = 0; i < workload.jobCount(); i++) {
            long duration = workload.minDurationMs()
                    + (long) (random.nextDouble() * (workload.maxDurationMs() - workload.minDurationMs() + 1));
            int priority = random.nextInt(5);
            Job job = new Job("bench-" + algo + "-" + i, duration, priority, "");
            pool.submit(job).whenComplete((r, t) -> allDone.countDown());
        }
        long submitElapsed = System.currentTimeMillis() - submitStart;

        // Wait for every job to finish (hard cap: 5 minutes).
        long drainStart = System.currentTimeMillis();
        boolean drained;
        try {
            drained = allDone.await(300_000, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            drained = false;
        }
        long drainElapsed = System.currentTimeMillis() - drainStart;

        Metrics m = metricsRegistry.getOrCreate(algo);
        long completed = m.getJobsCompleted();
        long failed = m.getJobsFailed();

        Map<String, Object> result = new HashMap<>();
        result.put("jobsSubmitted", workload.jobCount());
        result.put("jobsCompleted", completed);
        result.put("jobsFailed", failed);
        result.put("allDrained", drained);
        result.put("submitElapsedMs", submitElapsed);
        result.put("drainElapsedMs", drainElapsed);
        result.put("averageWaitingTimeMs", Math.round(m.getAverageWaitingTimeMs() * 100.0) / 100.0);
        result.put("averageTurnaroundTimeMs", Math.round(m.getAverageTurnaroundTimeMs() * 100.0) / 100.0);
        double seconds = drainElapsed / 1000.0;
        double throughput = seconds > 0 ? completed / seconds : 0.0;
        result.put("throughputJobsPerSecond", Math.round(throughput * 100.0) / 100.0);
        return result;
    }
}
