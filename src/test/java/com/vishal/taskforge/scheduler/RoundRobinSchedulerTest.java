package com.vishal.taskforge.scheduler;

import com.vishal.taskforge.model.Job;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** RoundRobin scheduling with job removal (cancellation) and time-slicing. */
class RoundRobinSchedulerTest {

    @Test
    void removeQueuedJobRemovesFromQueue() {
        Scheduler s = new RoundRobinScheduler();
        Job job1 = new Job("job1", 100, 1, "");
        Job job2 = new Job("job2", 200, 2, "");
        Job job3 = new Job("job3", 300, 3, "");

        s.submit(job1);
        s.submit(job2);
        s.submit(job3);

        assertThat(s.queueSize()).isEqualTo(3);

        boolean removed = s.remove(job2.getId());
        assertThat(removed).isTrue();
        assertThat(s.queueSize()).isEqualTo(2);

        // job1 and job3 should still be in queue
        Optional<Job> next1 = s.next();
        assertThat(next1).isPresent();
        assertThat(next1.get().getId()).isIn(job1.getId(), job3.getId());

        Optional<Job> next2 = s.next();
        assertThat(next2).isPresent();
        assertThat(next2.get().getId()).isIn(job1.getId(), job3.getId());

        Optional<Job> next3 = s.next();
        assertThat(next3).isEmpty();
    }

    @Test
    void removeNonExistentJobReturnsFalse() {
        Scheduler s = new RoundRobinScheduler();
        Job job = new Job("job1", 100, 1, "");

        s.submit(job);

        boolean removed = s.remove("nonexistent");
        assertThat(removed).isFalse();
        assertThat(s.queueSize()).isEqualTo(1);
    }

    @Test
    void removeTwiceReturnsFalseSecondTime() {
        Scheduler s = new RoundRobinScheduler();
        Job job = new Job("job1", 100, 1, "");

        s.submit(job);

        boolean first = s.remove(job.getId());
        assertThat(first).isTrue();
        boolean second = s.remove(job.getId());
        assertThat(second).isFalse();
        assertThat(s.queueSize()).isEqualTo(0);
    }
}