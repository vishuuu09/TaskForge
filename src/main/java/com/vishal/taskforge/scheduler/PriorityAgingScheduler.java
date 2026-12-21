package com.vishal.taskforge.scheduler;

import com.vishal.taskforge.model.Job;

import java.util.Comparator;
import java.util.PriorityQueue;
import java.util.Optional;

/**
 * Priority scheduling with aging (corrected implementation).
 *
 * <p>Lower priority numbers run first (e.g. priority 1 beats priority 5).
 * Every {@code AGING_INTERVAL_MS} a job waits in the queue its effective
 * priority is decremented by {@code AGING_STEP}, preventing starvation of
 * low-priority jobs under a steady stream of high-priority work.
 */
public class PriorityAgingScheduler implements Scheduler {

    /** How often (ms) aging is applied to waiting jobs. Non-final so tests can shorten it via reflection. */
    private static long AGING_INTERVAL_MS = 5_000;
    private static final int AGING_STEP = 1;

    /**
     * A queue entry that tracks both the raw priority of a job and the number
     * of aging steps that have been applied while it waited.
     */
    private static class QueueEntry {
        final Job job;
        int agingSteps;

        QueueEntry(Job job) {
            this.job = job;
            this.agingSteps = 0;
        }

        /** Effective priority after aging (lower runs first). */
        int effectivePriority() {
            return job.getPriority() + agingSteps * AGING_STEP;
        }

        void age() {
            agingSteps++;
        }
    }

    private static final Comparator<QueueEntry> BY_EFFECTIVE_PRIORITY =
            Comparator.comparingInt(QueueEntry::effectivePriority)
                      .thenComparingLong(e -> e.job.getSubmittedAt().toEpochMilli());

    private final PriorityQueue<QueueEntry> queue = new PriorityQueue<>(BY_EFFECTIVE_PRIORITY);

    private long lastAgingTime = System.currentTimeMillis();

    @Override
    public synchronized void submit(Job job) {
        maybeAge();
        queue.add(new QueueEntry(job));
    }

    @Override
    public synchronized Optional<Job> next() {
        maybeAge();
        QueueEntry entry = queue.poll();
        return Optional.ofNullable(entry == null ? null : entry.job);
    }

    @Override
    public synchronized boolean remove(String jobId) {
        maybeAge();
        return queue.removeIf(entry -> entry.job.getId().equals(jobId));
    }

    @Override
    public synchronized int queueSize() {
        return queue.size();
    }

    /** Decrement every waiting job's effective priority if enough time has elapsed. */
    private synchronized void maybeAge() {
        long now = System.currentTimeMillis();
        if (now - lastAgingTime < AGING_INTERVAL_MS) return;
        lastAgingTime = now;

        QueueEntry[] snapshot = queue.toArray(new QueueEntry[0]);
        queue.clear();
        for (QueueEntry entry : snapshot) {
            entry.age();
            queue.add(entry);
        }
    }
}
