package com.vishal.taskforge.model;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

import java.time.Instant;

/**
 * Persisted record of a completed job (job history). Stored in PostgreSQL in
 * production and H2 in tests.
 */
@Entity
public class JobRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String jobId;
    private String name;
    private long durationMs;
    private int priority;
    private String resource;

    @Enumerated(EnumType.STRING)
    private JobStatus status;

    private Instant submittedAt;
    private Instant startedAt;
    private Instant finishedAt;
    private long waitingTimeMs;
    private long turnaroundTimeMs;
    private String algorithm;

    protected JobRecord() {
    }

    public JobRecord(String jobId, String name, long durationMs, int priority,
                     String resource, JobStatus status, Instant submittedAt,
                     Instant startedAt, Instant finishedAt, long waitingTimeMs,
                     long turnaroundTimeMs, String algorithm) {
        this.jobId = jobId;
        this.name = name;
        this.durationMs = durationMs;
        this.priority = priority;
        this.resource = resource;
        this.status = status;
        this.submittedAt = submittedAt;
        this.startedAt = startedAt;
        this.finishedAt = finishedAt;
        this.waitingTimeMs = waitingTimeMs;
        this.turnaroundTimeMs = turnaroundTimeMs;
        this.algorithm = algorithm;
    }

    public Long getId() { return id; }
    public String getJobId() { return jobId; }
    public String getName() { return name; }
    public long getDurationMs() { return durationMs; }
    public int getPriority() { return priority; }
    public String getResource() { return resource; }
    public JobStatus getStatus() { return status; }
    public Instant getSubmittedAt() { return submittedAt; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getFinishedAt() { return finishedAt; }
    public long getWaitingTimeMs() { return waitingTimeMs; }
    public long getTurnaroundTimeMs() { return turnaroundTimeMs; }
    public String getAlgorithm() { return algorithm; }
}
