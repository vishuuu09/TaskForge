package com.vishal.taskforge.scheduler;

import com.vishal.taskforge.model.Job;

import java.util.Comparator;
import java.util.PriorityQueue;
import java.util.Optional;

/**
 * Shortest-Job-First scheduling. The job with the smallest estimated
 * duration is dispatched next. Ties are broken by submission order.
 */
public class SjfScheduler implements Scheduler {

    private static final Comparator<Job> BY_DURATION =
            Comparator.comparingLong(Job::getDurationMs)
                      .thenComparing(Job::getSubmittedAt);

    private final PriorityQueue<Job> queue = new PriorityQueue<>(BY_DURATION);

    @Override
    public synchronized void submit(Job job) {
        queue.add(job);
    }

    @Override
    public synchronized Optional<Job> next() {
        Job job = queue.poll();
        return Optional.ofNullable(job);
    }

    @Override
    public synchronized boolean remove(String jobId) {
        return queue.removeIf(job -> job.getId().equals(jobId));
    }

    @Override
    public synchronized int queueSize() {
        return queue.size();
    }
}
