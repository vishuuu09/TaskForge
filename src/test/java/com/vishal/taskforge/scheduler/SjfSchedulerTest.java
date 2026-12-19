package com.vishal.taskforge.scheduler;

import com.vishal.taskforge.model.Job;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** SJF dispatches the shortest job first regardless of submission order. */
class SjfSchedulerTest {

    @Test
    void returnsShortestJobFirst() {
        Scheduler s = new SjfScheduler();
        Job longJob = new Job("long", 500, 1, "");
        Job shortJob = new Job("short", 50, 5, "");
        Job medium = new Job("medium", 200, 3, "");

        s.submit(longJob);
        s.submit(shortJob);
        s.submit(medium);

        assertThat(s.next()).contains(shortJob);
        assertThat(s.next()).contains(medium);
        assertThat(s.next()).contains(longJob);
    }

    @Test
    void emptyQueueIsEmpty() {
        Scheduler s = new SjfScheduler();
        assertThat(s.next()).isEmpty();
    }
}
