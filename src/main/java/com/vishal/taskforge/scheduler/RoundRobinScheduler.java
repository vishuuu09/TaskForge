package com.vishal.taskforge.scheduler;

import com.vishal.taskforge.model.Job;

import java.util.Comparator;
import java.util.PriorityQueue;
import java.util.Queue;
import java.util.Optional;

/**
 * Round-Robin scheduling with a configurable time quantum.
 *
 * <p>Jobs are taken from a FIFO queue in turn. After a job has used one
 * quantum it is placed back at the tail of the queue so every job makes
 * progress. The actual quantum enforcement is handled by the worker pool;
 * this scheduler only provides the ordering.
 */
public class RoundRobinScheduler implements Scheduler {

    private final Queue<Job> queue = new java.util.LinkedList<>();
    private final int timeQuantumMs;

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
    }

    @Override
    public synchronized Optional<Job> next() {
        Job job = queue.poll();
        return Optional.ofNullable(job);
    }

    @Override
    public synchronized int queueSize() {
        return queue.size();
    }
}
