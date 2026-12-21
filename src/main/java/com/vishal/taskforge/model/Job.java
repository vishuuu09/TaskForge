package com.vishal.taskforge.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

/**
 * A schedulable unit of work submitted to TaskForge.
 *
 * <p>Each job carries a name, an estimated duration (in milliseconds), a
 * priority (lower number = higher priority) and an optional resource
 * requirement. Status transitions are: QUEUED &rarr; RUNNING &rarr;
 * COMPLETED/FAILED/CANCELLED.
 * <p>Status field is AtomicReference for thread safety when accessed from
 * multiple threads (e.g. WorkerPool with virtual threads). Timing fields
 * (startedAt, finishedAt) are set once from the worker thread and have
 * package-private visibility for Metrics to read safely.
 */
public class Job {

    private final String id;
    private final String name;
    private final long durationMs;
    private final int priority;
    private final String resource;

    private final AtomicReference<JobStatus> status;
    private Instant submittedAt;
    private Instant startedAt;
    private Instant finishedAt;
    private int retryCount;

    public Job(String name, long durationMs, int priority, String resource) {
        this.id = UUID.randomUUID().toString();
        this.name = name;
        this.durationMs = durationMs;
        this.priority = priority;
        this.resource = resource != null ? resource : "";
        this.status = new AtomicReference<>(JobStatus.QUEUED);
        this.submittedAt = Instant.now();
        this.startedAt = null;
        this.finishedAt = null;
        this.retryCount = 0;
    }

    // ---- getters -------------------------------------------------------
    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public long getDurationMs() {
        return durationMs;
    }

    public int getPriority() {
        return priority;
    }

    public String getResource() {
        return resource;
    }

    public JobStatus getStatus() {
        return status.get();
    }

    public Instant getSubmittedAt() {
        return submittedAt;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }

    public int getRetryCount() {
        return retryCount;
    }

    // ---- lifecycle -----------------------------------------------------
    public void start() {
        status.set(JobStatus.RUNNING);
        startedAt = Instant.now();
    }

    public void complete() {
        status.set(JobStatus.COMPLETED);
        finishedAt = Instant.now();
    }

    public void fail() {
        status.set(JobStatus.FAILED);
        finishedAt = Instant.now();
    }

    public void cancel() {
        status.set(JobStatus.CANCELLED);
        finishedAt = Instant.now();
    }

    public void incrementRetry() {
        retryCount++;
    }

    /** Returns waiting time in milliseconds (submitted to started), or 0 if not yet started. */
    public long waitingTimeMs() {
        if (startedAt == null) return 0;
        return startedAt.toEpochMilli() - submittedAt.toEpochMilli();
    }

    /** Returns turnaround time in milliseconds (submitted to finished), or elapsed time if still running. */
    public long turnaroundTimeMs() {
        Instant end = finishedAt != null ? finishedAt : Instant.now();
        return end.toEpochMilli() - submittedAt.toEpochMilli();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Job job = (Job) o;
        return Objects.equals(id, job.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        return "Job{id='" + id + "', name='" + name + "', priority=" + priority +
               ", status=" + status + "}";
    }
}