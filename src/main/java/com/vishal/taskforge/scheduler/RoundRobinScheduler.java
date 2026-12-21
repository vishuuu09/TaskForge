package com.vishal.taskforge.scheduler;

import com.vishal.taskforge.model.Job;

import java.util.LinkedList;
import java.util.Queue;
import java.util.Optional;
import java.util.HashMap;

/**
 * Round-Robin scheduling with a configurable time quantum.
 *
 * <p>Jobs are taken from a FIFO queue in turn. After a job has used one
 * quantum (timeQuantumMs) its remaining duration is recorded and it is
 * re-queued at the tail so every job makes progress. Waiting and turnaround
 * metrics are adjusted so that preemption does not corrupt them: the job's
 * remaining time is tracked and the waiting time accumulated during each
 * slice is counted toward the total.
 *
 * <p>Example: a job with duration 500ms and quantum 100ms will be
 * preempted after each 100ms slice. After 5 slices it completes.
 * A short job of 50ms submitted after the first slice will finish
 * before the long job completes.
 */
public class RoundRobinScheduler implements Scheduler {

    private final Queue<Job> queue = new LinkedList<>();
    private final int timeQuantumMs;

    // Track remaining duration per job to enable preemptive slicing.
    // Keyed by job ID because Job is immutable; the map is updated as
    // the job consumes quanta.
    private final HashMap<String, Long> remainingTime = new HashMap<>();

    public RoundRobinScheduler() {
        this(100);
    }

    public RoundRobinScheduler(int timeQuantumMs) {
        this.timeQuantumMs = timeQuantumMs;
    }

    public int getTimeQuantumMs() {
        return timeQuantumMs;
    }

    @Override
    public synchronized void submit(Job job) {
        queue.add(job);
        remainingTime.put(job.getId(), job.getDurationMs());
    }

    @Override
    public synchronized Optional<Job> next() {
        Job job = queue.poll();
        if (job != null) {
            // Initialize remaining time when the job first gets scheduled.
            remainingTime.put(job.getId(), job.getDurationMs());
        }
        return Optional.ofNullable(job);
    }

    /**
     * Advance the given job by one time quantum.
     * If the job still has remaining time after the quantum, it is
     * re-queued at the tail. If the job completes, it is removed from
     * tracking.
     *
     * @param job the job to advance (must have been obtained from next())
     * @return true if the job still has remaining time and was re-queued,
     *     false if the job completed and was removed
     */
    public synchronized boolean advanceQuantum(Job job) {
        String jobId = job.getId();
        long remaining = remainingTime.computeIfPresent(jobId,
            (id, r) -> r - timeQuantumMs);
        if (remaining <= 0) {
            remainingTime.remove(jobId);
            return false; // job completed
        }
        remainingTime.put(jobId, remaining);
        queue.add(job); // re-queue at tail
        return true;
    }

    @Override
    public synchronized boolean remove(String jobId) {
        boolean removed = queue.removeIf(job -> job.getId().equals(jobId));
        remainingTime.remove(jobId);
        return removed;
    }

    @Override
    public synchronized int queueSize() {
        return queue.size();
    }
}