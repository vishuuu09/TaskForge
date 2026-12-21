package com.vishal.taskforge.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for the Job lifecycle: construction defaults, status
 * transitions, timing calculations, and value-object semantics.
 */
class JobTest {

    @Test
    void constructorAppliesDefaultsAndNormalizesNullResource() {
        Job job = new Job("backup", 250, 3, null);

        assertThat(job.getId()).isNotBlank();
        assertThat(job.getName()).isEqualTo("backup");
        assertThat(job.getDurationMs()).isEqualTo(250);
        assertThat(job.getPriority()).isEqualTo(3);
        assertThat(job.getResource()).isEmpty();
        assertThat(job.getStatus()).isEqualTo(JobStatus.QUEUED);
        assertThat(job.getRetryCount()).isZero();
        assertThat(job.getSubmittedAt()).isNotNull();
        assertThat(job.getStartedAt()).isNull();
        assertThat(job.getFinishedAt()).isNull();
        // Not started yet, so waiting time is defined as 0.
        assertThat(job.waitingTimeMs()).isZero();
    }

    @Test
    void constructorKeepsProvidedResourceAndPriority() {
        Job job = new Job("load", 10, 7, "db-connection");
        assertThat(job.getResource()).isEqualTo("db-connection");
        assertThat(job.getPriority()).isEqualTo(7);
    }

    @Test
    void startThenCompleteSetsTimestampsAndMetricsStayConsistent() {
        Job job = new Job("quick", 100, 0, "");
        job.start();

        assertThat(job.getStatus()).isEqualTo(JobStatus.RUNNING);
        assertThat(job.getStartedAt()).isNotNull();
        // Turnaround is elapsed while running (finishedAt is null).
        assertThat(job.turnaroundTimeMs()).isGreaterThanOrEqualTo(0);

        // Let the job run for at least its estimated duration so turnaround
        // reflects real elapsed time rather than the estimate field.
        try { Thread.sleep(job.getDurationMs()); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        job.complete();

        assertThat(job.getStatus()).isEqualTo(JobStatus.COMPLETED);
        assertThat(job.getFinishedAt()).isNotNull();
        assertThat(job.getFinishedAt()).isAfterOrEqualTo(job.getStartedAt());
        assertThat(job.waitingTimeMs()).isGreaterThanOrEqualTo(0);
        assertThat(job.turnaroundTimeMs()).isGreaterThanOrEqualTo(job.getDurationMs());
    }

    @Test
    void failAndCancelRecordFinishedAtAndStatus() {
        Job failed = new Job("failing", 10, 0, "");
        failed.start();
        failed.fail();
        assertThat(failed.getStatus()).isEqualTo(JobStatus.FAILED);
        assertThat(failed.getFinishedAt()).isNotNull();

        Job cancelled = new Job("cancelled", 10, 0, "");
        cancelled.cancel();
        assertThat(cancelled.getStatus()).isEqualTo(JobStatus.CANCELLED);
        assertThat(cancelled.getFinishedAt()).isNotNull();
    }

    @Test
    void incrementRetryTracksRetryCount() {
        Job job = new Job("retry", 10, 0, "");
        assertThat(job.getRetryCount()).isZero();

        job.incrementRetry();
        job.incrementRetry();

        assertThat(job.getRetryCount()).isEqualTo(2);
    }

    @Test
    void equalsHashCodeAndToStringAreConsistent() {
        Job a = new Job("a", 10, 0, "");
        Job b = new Job("b", 10, 0, "");

        assertThat(a).isEqualTo(a);          // this == o
        assertThat(a).isNotEqualTo(b);       // different ids
        assertThat(a.equals(null)).isFalse(); // null check
        assertThat(a.equals("not a job")).isFalse(); // different class check
        assertThat(a.hashCode()).isEqualTo(a.hashCode());
        assertThat(a.toString())
                .contains("a")
                .contains("QUEUED")
                .contains("id='")
                .endsWith("}");
    }

    @Test
    void jobIsNotEqualToSnapshotWithSameFieldsButDifferentId() {
        Job original = new Job("same", 100, 2, "r1");
        // Constructing another job with identical fields still yields a new id.
        Job copy = new Job(original.getName(), original.getDurationMs(),
                original.getPriority(), original.getResource());

        assertThat(original).isNotEqualTo(copy);
        assertThat(original.hashCode()).isNotEqualTo(copy.hashCode());
        assertThat(copy.getName()).isEqualTo("same");
        assertThat(copy.getDurationMs()).isEqualTo(100);
    }
}