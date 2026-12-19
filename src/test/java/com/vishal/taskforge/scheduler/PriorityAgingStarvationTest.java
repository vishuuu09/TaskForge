package com.vishal.taskforge.scheduler;

import com.vishal.taskforge.model.Job;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Starvation test: a low-priority job eventually runs because of aging.
 * Ages are applied every AGING_INTERVAL_MS (5s) by default, so this test
 * uses reflection to shorten the interval, then verifies the low-priority
 * job is eventually selected ahead of fresh high-priority jobs.
 */
class PriorityAgingStarvationTest {

    @Test
    void lowPriorityJobEventuallyRunsAfterAging() throws Exception {
        PriorityAgingScheduler s = new PriorityAgingScheduler();

        // Shorten the aging interval via reflection so the test stays fast.
        java.lang.reflect.Field interval =
                PriorityAgingScheduler.class.getDeclaredField("AGING_INTERVAL_MS");
        interval.setAccessible(true);
        interval.setLong(null, 50);

        Job low = new Job("low", 50, 9, "");
        s.submit(low);

        // Immediately after submit, high priority would win.
        Job high1 = new Job("high1", 50, 1, "");
        Job high2 = new Job("high2", 50, 1, "");
        s.submit(high1);
        s.submit(high2);

        // High priority jobs go first.
        assertThat(s.next()).contains(high1);
        assertThat(s.next()).contains(high2);

        // Wait for aging to kick in so the low-priority job is dispatched.
        Optional<Job> next = s.next();
        assertThat(next).isPresent();
        assertThat(next.get()).isEqualTo(low);
    }
}
