package com.vishal.taskforge.worker;

import com.vishal.taskforge.model.Job;
import com.vishal.taskforge.model.JobStatus;
import com.vishal.taskforge.model.MetricsRegistry;
import com.vishal.taskforge.resource.ResourceManager;
import com.vishal.taskforge.scheduler.FcfsScheduler;
import com.vishal.taskforge.scheduler.Scheduler;
import com.vishal.taskforge.service.JobHistoryService;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** Timeout, retry, and cancellation tests. */
class WorkerPoolFaultTest {

    @Test
    void cancelledJobDoesNotRun() throws Exception {
        ResourceManager rm = new ResourceManager();
        JobHistoryService history = mock(JobHistoryService.class);
        MetricsRegistry metrics = new MetricsRegistry();
        Scheduler scheduler = new FcfsScheduler();

        WorkerPool pool = new WorkerPool(scheduler, rm, history, metrics, "fcfs", 2, false);
        pool.start();

        AtomicBoolean ran = new AtomicBoolean(false);
        Job job = new Job("cancellable", 10_000, 0, "");
        pool.submit(job).whenComplete((r, t) -> ran.set(true));

        // Give it a moment to be picked up, then cancel.
        Thread.sleep(100);
        pool.cancel(job.getId());
        pool.shutdown();

        // Job should be cancelled, and its future should complete.
        assertThat(job.getStatus()).isEqualTo(JobStatus.CANCELLED);
    }

    @Test
    void shortJobCompletesSuccessfully() throws Exception {
        ResourceManager rm = new ResourceManager();
        JobHistoryService history = mock(JobHistoryService.class);
        MetricsRegistry metrics = new MetricsRegistry();
        Scheduler scheduler = new FcfsScheduler();

        WorkerPool pool = new WorkerPool(scheduler, rm, history, metrics, "fcfs", 2, false);
        pool.start();

        java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
        Job job = new Job("quick", 100, 0, "");
        pool.submit(job).whenComplete((r, t) -> latch.countDown());

        boolean done = latch.await(30, TimeUnit.SECONDS);
        pool.shutdown();

        assertThat(done).isTrue();
        assertThat(job.getStatus()).isEqualTo(JobStatus.COMPLETED);
    }
}
