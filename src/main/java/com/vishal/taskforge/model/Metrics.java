package com.vishal.taskforge.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Aggregate metrics for a scheduling algorithm. Updated by the scheduler
 * workers as jobs complete so the dashboard and benchmark can read live
 * statistics.
 * <p>
 * Throughput uses a sliding window of completion timestamps so that the rate
 * reflects recent activity rather than cumulative totals from process start.
 * The {@code windowStart}/{@code lastUpdated} fields are preserved for
 * backward compatibility with existing tests and dashboards.
 */
public class Metrics {

    private final String algorithm;
    private long jobsSubmitted;
    private long jobsCompleted;
    private long jobsFailed;
    private long totalWaitingTimeMs;
    private long totalTurnaroundTimeMs;
    private Instant lastUpdated;
    private Instant windowStart;
    // Sliding window: completion timestamps for the "last N" window
    private final List<Instant> completionTimestamps = new ArrayList<>();
    private static final int SLIDING_WINDOW_SIZE = 50;

    public Metrics(String algorithm) {
        this.algorithm = algorithm;
        this.lastUpdated = Instant.now();
        this.windowStart = lastUpdated;
    }

    public synchronized void recordCompletion(Job job) {
        jobsCompleted++;
        totalWaitingTimeMs += job.waitingTimeMs();
        totalTurnaroundTimeMs += job.turnaroundTimeMs();
        Instant now = Instant.now();
        completionTimestamps.add(now);
        if (completionTimestamps.size() > SLIDING_WINDOW_SIZE) {
            completionTimestamps.remove(0);
        }
        this.lastUpdated = now;
    }

    public synchronized void recordFailure() {
        jobsFailed++;
        this.lastUpdated = Instant.now();
    }

    public synchronized void recordSubmission() {
        jobsSubmitted++;
        this.lastUpdated = Instant.now();
    }

    public String getAlgorithm() {
        return algorithm;
    }

    public long getJobsSubmitted() {
        return jobsSubmitted;
    }

    public long getJobsCompleted() {
        return jobsCompleted;
    }

    public long getJobsFailed() {
        return jobsFailed;
    }

    public double getAverageWaitingTimeMs() {
        return jobsCompleted == 0 ? 0.0 : (double) totalWaitingTimeMs / jobsCompleted;
    }

    public double getAverageTurnaroundTimeMs() {
        return jobsCompleted == 0 ? 0.0 : (double) totalTurnaroundTimeMs / jobsCompleted;
    }

    /** Cumulative throughput: jobsCompleted / (lastUpdated - windowStart) in seconds. */
    public double getThroughputJobsPerSecond() {
        if (jobsCompleted == 0) return 0.0;
        long elapsed = lastUpdated.toEpochMilli() - windowStart.toEpochMilli();
        if (elapsed <= 0) return 0.0;
        return jobsCompleted / (elapsed / 1000.0);
    }

    /** Sliding-window throughput: jobsCompleted / (newestComplete - oldestComplete in window). */
    public double getThroughputSlidingWindowPerSecond() {
        if (completionTimestamps.size() < 2) return 0.0;
        long windowStartMs = completionTimestamps.get(0).toEpochMilli();
        long windowEndMs = completionTimestamps.get(completionTimestamps.size() - 1).toEpochMilli();
        long elapsed = windowEndMs - windowStartMs;
        if (elapsed <= 0) return (double) jobsCompleted / SLIDING_WINDOW_SIZE;
        return (double) jobsCompleted / (elapsed / 1000.0);
    }

    public Instant getLastUpdated() {
        return lastUpdated;
    }

    public Instant getWindowStart() {
        return windowStart;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Metrics metrics = (Metrics) o;
        return Objects.equals(algorithm, metrics.algorithm);
    }

    @Override
    public int hashCode() {
        return Objects.hash(algorithm);
    }
}