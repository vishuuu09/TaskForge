package com.vishal.taskforge.resource;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListSet;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Manages access to shared named resources (e.g. "DB connection", "file lock").
 *
 * <p>To avoid deadlock, every resource is assigned a fixed global order and a
 * job requesting multiple resources must acquire them in ascending order. A
 * {@link DeadlockDetector} builds a wait-for graph from currently held and
 * requested resources and reports any cycle.
 */
public class ResourceManager {

    private final Map<String, ReentrantLock> locks = new ConcurrentHashMap<>();
    private final Map<String, String> holder = new ConcurrentHashMap<>();       // resource -> jobId
    private final Map<String, String> waiter = new ConcurrentHashMap<>();       // jobId -> resource it waits for
    private final DeadlockDetector deadlockDetector = new DeadlockDetector();
    private final ReentrantLock stateLock = new ReentrantLock();

    private int acquisitionOrder = 0;
    private final Map<String, Long> jobAcquisitionOrder = new ConcurrentHashMap<>();

    /**
     * Records the acquisition order for a job. Jobs that acquire resources earlier
     * are considered "older" and should be preserved; the youngest (last-acquired)
     * job in a cycle is the one to fail.
     */
    public void recordAcquisitionOrder(String jobId) {
        acquisitionOrder++;
        jobAcquisitionOrder.put(jobId, (long) acquisitionOrder);
    }

    /**
     * Returns the acquisition order for a job, or -1 if not recorded.
     */
    public long getAcquisitionOrder(String jobId) {
        return jobAcquisitionOrder.getOrDefault(jobId, -1L);
    }
    public boolean acquire(String jobId, String resource, long timeoutMs) {
        ReentrantLock lock = locks.computeIfAbsent(resource, r -> new ReentrantLock());
        boolean acquired;
        try {
            acquired = lock.tryLock(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
        if (acquired) {
            stateLock.lock();
            try {
                holder.put(resource, jobId);
                waiter.remove(jobId);
                jobAcquisitionOrder.put(jobId, (long) acquisitionOrder);
            } finally {
                stateLock.unlock();
            }
            return true;
        }
        // Record that jobId is waiting on this resource for deadlock detection.
        stateLock.lock();
        try {
            waiter.put(jobId, resource);
        } finally {
            stateLock.unlock();
        }
        return false;
    }

    /** Release a resource previously acquired by a job. */
    public void release(String jobId, String resource) {
        ReentrantLock lock = locks.get(resource);
        if (lock != null && lock.isHeldByCurrentThread()) {
            lock.unlock();
        }
        stateLock.lock();
        try {
            if (holder.get(resource) != null && holder.get(resource).equals(jobId)) {
                holder.remove(resource);
            }
            waiter.remove(jobId);
        } finally {
            stateLock.unlock();
        }
    }

    /** Check whether the current wait-for graph contains a cycle (deadlock). */
    public boolean detectDeadlock() {
        stateLock.lock();
        try {
            return deadlockDetector.hasCycle(holder, waiter);
        } finally {
            stateLock.unlock();
        }
    }

    /** Get the holder map (resource -> jobId that holds it). */
    public Map<String, String> getHolder() {
        return holder;
    }

    /** Get the waiter map (jobId -> resource it waits for). */
    public Map<String, String> getWaiter() {
        return waiter;
    }

    public int getHeldCount() {
        stateLock.lock();
        try { return holder.size(); } finally { stateLock.unlock(); }
    }

    public int getWaitingCount() {
        stateLock.lock();
        try { return waiter.size(); } finally { stateLock.unlock(); }
    }
}
