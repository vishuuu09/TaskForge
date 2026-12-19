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

    /**
     * Acquire a single resource for a job. Blocks until the resource is free
     * or the job's estimated duration elapses. Returns true if acquired.
     */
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

    public int getHeldCount() {
        stateLock.lock();
        try { return holder.size(); } finally { stateLock.unlock(); }
    }

    public int getWaitingCount() {
        stateLock.lock();
        try { return waiter.size(); } finally { stateLock.unlock(); }
    }
}
