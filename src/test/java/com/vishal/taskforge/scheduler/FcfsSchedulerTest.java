package com.vishal.taskforge.scheduler;

import com.vishal.taskforge.model.Job;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** FCFS dispatches jobs in submission order. */
class FcfsSchedulerTest {

    @Test
    void returnsJobsInSubmissionOrder() {
        Scheduler s = new FcfsScheduler();
        Job a = new Job("a", 100, 3, "");
        Job b = new Job("b", 50, 1, "");
        Job c = new Job("c", 200, 2, "");

        s.submit(a);
        s.submit(b);
        s.submit(c);

        assertThat(s.queueSize()).isEqualTo(3);
        assertThat(s.next()).contains(a);
        assertThat(s.next()).contains(b);
        assertThat(s.next()).contains(c);
        assertThat(s.next()).isEmpty();
        assertThat(s.queueSize()).isZero();
    }

    @Test
    void nextOnEmptyQueueIsEmpty() {
        Scheduler s = new FcfsScheduler();
        assertThat(s.next()).isEmpty();
    }
}
