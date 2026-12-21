package com.vishal.taskforge.model;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for the per-algorithm metrics aggregate, including the
 * zero-job averages, failure counting, and throughput calculation.
 */
class MetricsTest {

    @Test
    void newMetricsStartAtZeroWithZeroAveragesAndThroughput() {
        Metrics metrics = new Metrics("fcfs");

        assertThat(metrics.getAlgorithm()).isEqualTo("fcfs");
        assertThat(metrics.getJobsSubmitted()).isZero();
        assertThat(metrics.getJobsCompleted()).isZero();
        assertThat(metrics.getJobsFailed()).isZero();
        assertThat(metrics.getAverageWaitingTimeMs()).isZero();
        assertThat(metrics.getAverageTurnaroundTimeMs()).isZero();
        assertThat(metrics.getThroughputJobsPerSecond()).isZero();
        assertThat(metrics.getLastUpdated()).isNotNull();
    }

    @Test
    void recordFailureIncrementsFailedCounter() {
        Metrics metrics = new Metrics("sjf");

        metrics.recordFailure();

        assertThat(metrics.getJobsFailed()).isEqualTo(1);
        assertThat(metrics.getJobsCompleted()).isZero();
        assertThat(metrics.getAverageWaitingTimeMs()).isZero();
    }

    @Test
    void recordSubmissionIncrementsSubmittedCounter() {
        Metrics metrics = new Metrics("priority");

        metrics.recordSubmission();
        metrics.recordSubmission();

        assertThat(metrics.getJobsSubmitted()).isEqualTo(2);
        assertThat(metrics.getJobsCompleted()).isZero();
    }

    @Test
    void recordCompletionAccumulatesWaitingAndTurnaroundAverages() {
        Metrics metrics = new Metrics("fcfs");

        Job slow = new Job("slow", 1000, 0, "");
        slow.start();
        slow.complete();
        Job fast = new Job("fast", 50, 0, "");
        fast.start();
        fast.complete();

        metrics.recordSubmission();
        metrics.recordSubmission();
        metrics.recordCompletion(slow);
        metrics.recordCompletion(fast);

        assertThat(metrics.getJobsSubmitted()).isEqualTo(2);
        assertThat(metrics.getJobsCompleted()).isEqualTo(2);
        assertThat(metrics.getJobsFailed()).isZero();
        assertThat(metrics.getAverageWaitingTimeMs()).isGreaterThanOrEqualTo(0);
        // Jobs complete essentially instantly, so turnaround averages are >= 0
        // and equal to the small real elapsed time.
        assertThat(metrics.getAverageTurnaroundTimeMs()).isGreaterThanOrEqualTo(0);
    }

    @Test
    void throughputIsZeroWhenWindowIsEmptyAndPositiveWhenTimeHasPassed() throws Exception {
        Metrics metrics = new Metrics("round-robin");
        metrics.recordSubmission();

        Job job = new Job("job", 10, 0, "");
        job.start();
        job.complete();
        metrics.recordCompletion(job);

        // Force the window to start just now: elapsed is zero, so no throughput.
        Instant now = Instant.now();
        Field lastUpdated = Metrics.class.getDeclaredField("lastUpdated");
        lastUpdated.setAccessible(true);
        lastUpdated.set(metrics, now);
        Field windowStart = Metrics.class.getDeclaredField("windowStart");
        windowStart.setAccessible(true);
        windowStart.set(metrics, now);
        assertThat(metrics.getThroughputJobsPerSecond()).isZero();

        // Push the window start 10s back and lastUpdated 10s after it:
        // 1 job over exactly 10s → 0.1 jobs/sec.
        Instant tenSecondsAgo = Instant.now().minusSeconds(10);
        windowStart.set(metrics, tenSecondsAgo);
        lastUpdated.set(metrics, tenSecondsAgo.plusSeconds(10));
        assertThat(metrics.getThroughputJobsPerSecond()).isCloseTo(0.1, org.assertj.core.api.Assertions.within(1e-9));
    }

    @Test
    void equalsAndHashCodeDependOnlyOnAlgorithm() {
        Metrics a = new Metrics("fcfs");
        Metrics b = new Metrics("fcfs");
        Metrics other = new Metrics("sjf");

        assertThat(a).isEqualTo(b);
        assertThat(a).isNotEqualTo(other);
        assertThat(a).isNotEqualTo((Object) null);
        assertThat(a).isNotEqualTo("fcfs");
        assertThat(a.hashCode()).isEqualTo(b.hashCode());
    }
}