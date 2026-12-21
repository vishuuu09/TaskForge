package com.vishal.taskforge.scheduler;

import com.vishal.taskforge.model.Job;

import java.util.Comparator;
import java.util.PriorityQueue;
import java.util.Queue;
import java.util.Optional;

/**
 * First-Come, First-Served scheduling. Jobs are dispatched in submission
 * order using a plain FIFO queue.
 */
public class FcfsScheduler implements Scheduler {

    private final Queue<Job> queue = new java.util.LinkedList<>();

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
