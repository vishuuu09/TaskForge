package com.vishal.taskforge.scheduler;

import com.vishal.taskforge.model.Job;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Priority + aging ordering behavior.
 *
 * <p>The implementation increments the priority number while aging, which is
 * the opposite of what its Javadoc claims: an aged job ranks LOWER and runs
 * later. {@link PriorityAgingStarvationTest} pins that inversion with a
 * regression test; here we only cover ordering and the aging path itself.
 */
class PriorityAgingSchedulerTest {

    private static final long DEFAULT_AGING_INTERVAL_MS = 5_000;

    @AfterEach
    void restoreAgingInterval() throws Exception {
        setAgingInterval(DEFAULT_AGING_INTERVAL_MS);
    }

    @Test
    void highPriorityRunsFirst() {
        Scheduler s = new PriorityAgingScheduler();
        Job low = new Job("low", 50, 5, "");
        Job high = new Job("high", 50, 1, "");

        s.submit(low);
        s.submit(high);

        assertThat(s.next()).contains(high);
        assertThat(s.next()).contains(low);
        assertThat(s.queueSize()).isZero();
    }

    @Test
    void samePriorityIsOrderedBySubmissionTime() {
        Scheduler s = new PriorityAgingScheduler();
        Job first = new Job("first", 100, 2, "");
        Job second = new Job("second", 100, 2, "");

        s.submit(first);
        s.submit(second);

        assertThat(s.next()).contains(first);
        assertThat(s.next()).contains(second);
    }

    @Test
    void agingPathRunsAndDrainsTheQueue() throws Exception {
        PriorityAgingScheduler scheduler = new PriorityAgingScheduler();
        setAgingInterval(50);

        Job low = new Job("low", 100, 9, "");
        scheduler.submit(low);

        // Exceed the shortened interval so maybeAge() ages the queued entry.
        Thread.sleep(150);

        Optional<Job> next = scheduler.next();

        assertThat(next).isPresent();
        assertThat(next.get()).isEqualTo(low);
        assertThat(scheduler.queueSize()).isZero();
    }

    @Test
    void emptyQueueReturnsEmptyOptional() {
        Scheduler s = new PriorityAgingScheduler();
        assertThat(s.next()).isEmpty();
        assertThat(s.queueSize()).isZero();
    }

    private static void setAgingInterval(long millis) throws Exception {
        Field interval = PriorityAgingScheduler.class.getDeclaredField("AGING_INTERVAL_MS");
        interval.setAccessible(true);
        interval.setLong(null, millis);
    }
}