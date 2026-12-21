package com.vishal.taskforge.scheduler;

import com.vishal.taskforge.model.Job;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Aging-interval test that keeps the suite fast by shortening the static
 * interval via reflection and restoring it afterwards.
 *
 * <p>This test pins the CURRENT (buggy) behavior of
 * {@link PriorityAgingScheduler}: aging increments the priority number, so an
 * older job with a numerically higher priority is pushed further behind and
 * never overtakes a newer job with a lower priority number. A correct
 * implementation would decrement the effective priority, letting the older job
 * catch up after roughly two aging intervals. If the implementation is fixed,
 * the ordering assertions here must be inverted.
 */
class PriorityAgingStarvationTest {

    private static final long DEFAULT_AGING_INTERVAL_MS = 5_000;

    @AfterEach
    void restoreAgingInterval() throws Exception {
        setAgingInterval(DEFAULT_AGING_INTERVAL_MS);
    }

    @Test
    void agingIsInvertedSoOlderLowerPriorityJobNeverOvertakes() throws Exception {
        PriorityAgingScheduler scheduler = new PriorityAgingScheduler();
        setAgingInterval(50);

        Job older = new Job("older", 100, 5, "");
        Job newer = new Job("newer", 100, 4, "");
        scheduler.submit(older);
        scheduler.submit(newer);

        // Force several aging passes without dequeuing the two jobs of
        // interest. Trigger jobs have a much lower priority (higher number)
        // and stay behind them, but each submit runs maybeAge().
        for (int i = 0; i < 4; i++) {
            scheduler.submit(new Job("trigger-" + i, 10, 1000, ""));
            Thread.sleep(60);
        }

        // Correct aging would decrement older's effective priority (5 -> 1)
        // and let it run before newer; the current implementation increments it
        // (5 -> 9), so newer still wins.
        assertThat(scheduler.next()).contains(newer);
        assertThat(scheduler.next()).contains(older);

        // Only the four trigger jobs remain; both jobs of interest were aged.
        assertThat(scheduler.queueSize()).isEqualTo(4);
    }

    private static void setAgingInterval(long millis) throws Exception {
        Field interval = PriorityAgingScheduler.class.getDeclaredField("AGING_INTERVAL_MS");
        interval.setAccessible(true);
        interval.setLong(null, millis);
    }
}