package com.vishal.taskforge.resource;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Deadlock tests against the real {@link ResourceManager}: a genuine wait-for
 * cycle must be observable through {@code detectDeadlock()}, and the
 * wait-for graph must clear once the conflicting acquisitions are released.
 */
class DeadlockTest {

    @Test
    void oppositeOrderAcquisitionDoesNotDeadlock() throws Exception {
        ResourceManager rm = new ResourceManager();

        Thread t1 = new Thread(() -> {
            // Job A holds R1, waits for R2
            rm.acquire("jobA", "R1", 2000);
            rm.acquire("jobA", "R2", 2000);
            rm.release("jobA", "R2");
            rm.release("jobA", "R1");
        });

        Thread t2 = new Thread(() -> {
            // Job B holds R2, waits for R1 (opposite order)
            rm.acquire("jobB", "R2", 2000);
            rm.acquire("jobB", "R1", 2000);
            rm.release("jobB", "R1");
            rm.release("jobB", "R2");
        });

        t1.start();
        t2.start();
        t1.join(10_000);
        t2.join(10_000);

        assertThat(t1.isAlive()).as("thread 1 should not be stuck").isFalse();
        assertThat(t2.isAlive()).as("thread 2 should not be stuck").isFalse();
        assertThat(rm.detectDeadlock()).isFalse();
    }

    @Test
    void detectorFindsCycleWhenTwoJobsHoldEachOthersResources() throws Exception {
        ResourceManager rm = new ResourceManager();
        CountDownLatch aHoldsR1 = new CountDownLatch(1);
        CountDownLatch bHoldsR2 = new CountDownLatch(1);
        CountDownLatch aRelease = new CountDownLatch(1);
        CountDownLatch bRelease = new CountDownLatch(1);

        Thread jobA = new Thread(() -> {
            rm.acquire("jobA", "R1", 2000);
            aHoldsR1.countDown();
            awaitQuietly(bHoldsR2);
            // R2 is held by B: this blocks for 300ms, then fails and records A -> R2.
            rm.acquire("jobA", "R2", 300);
            awaitQuietly(aRelease);
            rm.release("jobA", "R1");
            rm.release("jobA", "R2");
        }, "jobA");

        Thread jobB = new Thread(() -> {
            rm.acquire("jobB", "R2", 2000);
            bHoldsR2.countDown();
            awaitQuietly(aHoldsR1);
            // R1 is held by A: blocks for 300ms, then fails and records B -> R1.
            rm.acquire("jobB", "R1", 300);
            awaitQuietly(bRelease);
            rm.release("jobB", "R2");
            rm.release("jobB", "R1");
        }, "jobB");

        jobA.start();
        jobB.start();

        assertThat(aHoldsR1.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(bHoldsR2.await(5, TimeUnit.SECONDS)).isTrue();

        // Both second acquisitions must time out and be recorded as waits,
        // forming A -> R2 -> B -> R1 -> A.
        awaitUntil(() -> rm.getWaitingCount() == 2, 5_000);

        assertThat(rm.getHeldCount()).isEqualTo(2);
        assertThat(rm.detectDeadlock())
                .as("wait-for cycle must be detected")
                .isTrue();

        // Release both held resources; the timed-out threads then drain the
        // waiters and clear the cycle.
        aRelease.countDown();
        bRelease.countDown();

        jobA.join(5_000);
        jobB.join(5_000);

        assertThat(jobA.isAlive()).isFalse();
        assertThat(jobB.isAlive()).isFalse();
        assertThat(rm.detectDeadlock()).isFalse();
        assertThat(rm.getHeldCount()).isZero();
        assertThat(rm.getWaitingCount()).isZero();
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void awaitUntil(java.util.function.BooleanSupplier condition, long timeoutMs)
            throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(20);
        }
        throw new AssertionError("condition not met within " + timeoutMs + " ms");
    }
}