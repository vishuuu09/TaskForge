package com.vishal.taskforge.resource;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for the resource manager bookkeeping: holder/waiter tracking,
 * reentrancy, timeouts, release safety with the wrong job id, and the
 * interrupt path of a timed acquisition.
 */
class ResourceManagerTest {

    @Test
    void acquireThenReleaseTracksHolderAndWaiterCounts() {
        ResourceManager rm = new ResourceManager();

        assertThat(rm.acquire("jobA", "R1", 1000)).isTrue();
        assertThat(rm.getHeldCount()).isEqualTo(1);
        assertThat(rm.getWaitingCount()).isZero();

        rm.release("jobA", "R1");

        assertThat(rm.getHeldCount()).isZero();
        assertThat(rm.getWaitingCount()).isZero();
    }

    @Test
    void acquireTimesOutAndRecordsWaiterWhenResourceIsHeld() throws Exception {
        ResourceManager rm = new ResourceManager();

        CountDownLatch holderStarted = new CountDownLatch(1);
        CountDownLatch holderDone = new CountDownLatch(1);
        Thread holder = new Thread(() -> {
            holderStarted.countDown();
            boolean ok = rm.acquire("holder", "R1", 2_000);
            if (!ok) throw new IllegalStateException("holder failed to acquire");
            try {
                holderDone.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            rm.release("holder", "R1");
        });
        holder.start();
        assertThat(holderStarted.await(5, TimeUnit.SECONDS)).isTrue();

        // Give the holder a moment to grab the lock before jobB times out.
        Thread.sleep(50);

        boolean acquired = rm.acquire("jobB", "R1", 100);

        assertThat(acquired).isFalse();
        assertThat(rm.getWaitingCount()).isEqualTo(1);
        assertThat(rm.getHeldCount()).isEqualTo(1);
        assertThat(rm.detectDeadlock()).isFalse();

        holderDone.countDown();
        holder.join(5_000);
    }

    @Test
    void releaseRemovesOnlyTheMatchingHolder() {
        ResourceManager rm = new ResourceManager();
        assertThat(rm.acquire("jobA", "R1", 1000)).isTrue();

        // Releasing with a different job id must not clear the real holder.
        rm.release("jobB", "R1");
        assertThat(rm.getHeldCount()).isEqualTo(1);

        rm.release("jobA", "R1");
        assertThat(rm.getHeldCount()).isZero();
    }

    @Test
    void releaseOfUnknownResourceIsHarmless() {
        ResourceManager rm = new ResourceManager();

        assertThat(rm.acquire("jobA", "R1", 1000)).isTrue();
        rm.release("jobA", "does-not-exist");

        assertThat(rm.getHeldCount()).isEqualTo(1);
        rm.release("jobA", "R1");
        assertThat(rm.getHeldCount()).isZero();
    }

    @Test
    void sameJobReacquiringItsOwnResourceIsReentrant() {
        ResourceManager rm = new ResourceManager();

        assertThat(rm.acquire("jobA", "R1", 1000)).isTrue();
        assertThat(rm.acquire("jobA", "R1", 1000)).isTrue();

        rm.release("jobA", "R1");
        rm.release("jobA", "R1");

        assertThat(rm.getHeldCount()).isZero();
    }

    @Test
    void waiterAcquiresAfterHolderReleases() throws Exception {
        ResourceManager rm = new ResourceManager();
        assertThat(rm.acquire("jobA", "R1", 1000)).isTrue();

        CountDownLatch acquired = new CountDownLatch(1);
        Thread waiter = new Thread(() -> {
            boolean ok = rm.acquire("jobB", "R1", 5000);
            if (ok) {
                acquired.countDown();
            }
        });
        waiter.start();

        Thread.sleep(150); // let the waiter block on the held lock

        rm.release("jobA", "R1");

        assertThat(acquired.await(5, TimeUnit.SECONDS)).isTrue();
        waiter.join(5_000);

        // The waiter now holds the resource, and the stale waiter record is gone.
        assertThat(rm.getHeldCount()).isEqualTo(1);
        assertThat(rm.getWaitingCount()).isZero();
    }

    @Test
    void interruptedAcquisitionReturnsFalseWithoutRecordingWaiter() throws Exception {
        ResourceManager rm = new ResourceManager();
        assertThat(rm.acquire("holder", "R1", 5000)).isTrue();

        CountDownLatch blocked = new CountDownLatch(1);
        CountDownLatch finished = new CountDownLatch(1);
        AtomicBoolean acquired = new AtomicBoolean();

        Thread caller = new Thread(() -> {
            blocked.countDown();
            acquired.set(rm.acquire("jobB", "R1", 30_000));
            finished.countDown();
        });
        caller.start();

        assertThat(blocked.await(5, TimeUnit.SECONDS)).isTrue();
        Thread.sleep(100); // let the caller enter tryLock
        caller.interrupt();

        assertThat(finished.await(5, TimeUnit.SECONDS)).isTrue();
        caller.join(5_000);

        assertThat(acquired).as("interrupted acquisition must fail").isFalse();
        // The InterruptedException path must not record a stale waiter entry.
        assertThat(rm.getWaitingCount()).isZero();
        assertThat(rm.getHeldCount()).isEqualTo(1);
    }
}