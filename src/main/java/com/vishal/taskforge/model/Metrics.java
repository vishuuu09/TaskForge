package com.vishal.taskforge.model;

import java.time.Instant;
import java.util.Objects;

/**
 * Aggregate metrics for a scheduling algorithm. Updated by the scheduler
 * workers as jobs complete so the dashboard and benchmark can read live
 * statistics.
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

    public Metrics(String algorithm) {
        this.algorithm = algorithm;
        this.lastUpdated = Instant.now();
        this.windowStart = lastUpdated;
    }

    public synchronized void recordCompletion(Job job) {
        jobsCompleted++;
        totalWaitingTimeMs += job.waitingTimeMs();
        totalTurnaroundTimeMs += job.turnaroundTimeMs();
        lastUpdated = Instant.now();
    }

    public synchronized void recordFailure() {
        jobsFailed++;
        lastUpdated = Instant.now();
    }

    public synchronized void recordSubmission() {
        jobsSubmitted++;
        lastUpdated = Instant.now();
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

    public double getThroughputJobsPerSecond() {
        if (jobsCompleted == 0) return 0.0;
        long elapsed = lastUpdated.toEpochMilli() - submittedWindowStart().toEpochMilli();
        if (elapsed <= 0) return 0.0;
        return jobsCompleted / (elapsed / 1000.0);
    }

    private Instant submittedWindowStart() {
        return windowStart;
    }

    public Instant getLastUpdated() {
        return lastUpdated;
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
