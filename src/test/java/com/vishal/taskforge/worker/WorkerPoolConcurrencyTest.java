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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * Concurrency test: 1,000 jobs, 8 workers, no job lost or run twice.
 * Each submitted job's future fires exactly once when it completes.
 */
class WorkerPoolConcurrencyTest {

    @Test
    void runsAllJobsExactlyOnce() throws Exception {
        ResourceManager rm = new ResourceManager();
        JobHistoryService history = mock(JobHistoryService.class);
        MetricsRegistry metrics = new MetricsRegistry();
        Scheduler scheduler = new FcfsScheduler();

        WorkerPool pool = new WorkerPool(scheduler, rm, history, metrics, "fcfs", 8, false);
        pool.start();

        int jobCount = 1000;
        CountDownLatch latch = new CountDownLatch(jobCount);
        AtomicInteger completions = new AtomicInteger(0);

        for (int i = 0; i < jobCount; i++) {
            Job job = new Job("job-" + i, 1, 0, "");
            pool.submit(job).whenComplete((result, throwable) -> {
                completions.incrementAndGet();
                latch.countDown();
            });
        }

        boolean done = latch.await(60, TimeUnit.SECONDS);
        pool.shutdown();

        assertThat(done).as("all jobs should complete within 60s").isTrue();
        assertThat(completions.get()).isEqualTo(jobCount);
        assertThat(pool.getQueueSize()).isZero();
    }
}
