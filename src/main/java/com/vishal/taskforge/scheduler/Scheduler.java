package com.vishal.taskforge.scheduler;

import com.vishal.taskforge.model.Job;

import java.util.Optional;

/**
 * Pluggable scheduling policy. Each implementation decides which queued job
 * to run next.
 */
public interface Scheduler {

    /** Add a job to the ready queue. */
    void submit(Job job);

    /** Remove and return the next job to run, or empty if the queue is empty. */
    Optional<Job> next();

    /** Remove a specific job from the ready queue (used on cancellation). Returns true if removed. */
    boolean remove(String jobId);

    /** Current number of jobs waiting in the queue. */
    int queueSize();

    /** Shut the scheduler down gracefully. */
    default void shutdown() {
    }
}
