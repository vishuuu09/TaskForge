package com.vishal.taskforge.model;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for the persisted JobRecord entity: the full constructor must map
 * every field, and the JPA-protected no-arg constructor must produce a
 * usable empty entity.
 */
class JobRecordTest {

    @Test
    void fullConstructorExposesEveryField() {
        Instant submitted = Instant.parse("2026-01-02T03:04:05Z");
        Instant started = submitted.plusSeconds(1);
        Instant finished = started.plusSeconds(2);

        JobRecord record = new JobRecord(
                "job-1", "backup", 500, 3, "db",
                JobStatus.COMPLETED, submitted, started, finished, 250, 600, "fcfs");

        assertThat(record.getId()).isNull(); // not persisted yet
        assertThat(record.getJobId()).isEqualTo("job-1");
        assertThat(record.getName()).isEqualTo("backup");
        assertThat(record.getDurationMs()).isEqualTo(500);
        assertThat(record.getPriority()).isEqualTo(3);
        assertThat(record.getResource()).isEqualTo("db");
        assertThat(record.getStatus()).isEqualTo(JobStatus.COMPLETED);
        assertThat(record.getSubmittedAt()).isEqualTo(submitted);
        assertThat(record.getStartedAt()).isEqualTo(started);
        assertThat(record.getFinishedAt()).isEqualTo(finished);
        assertThat(record.getWaitingTimeMs()).isEqualTo(250);
        assertThat(record.getTurnaroundTimeMs()).isEqualTo(600);
        assertThat(record.getAlgorithm()).isEqualTo("fcfs");
    }

    @Test
    void protectedNoArgConstructorCreatesEmptyPersistableEntity() throws Exception {
        Constructor<JobRecord> ctor = JobRecord.class.getDeclaredConstructor();
        ctor.setAccessible(true);

        JobRecord record = ctor.newInstance();

        assertThat(record.getId()).isNull();
        assertThat(record.getJobId()).isNull();
        assertThat(record.getName()).isNull();
        assertThat(record.getDurationMs()).isZero();
        assertThat(record.getPriority()).isZero();
        assertThat(record.getResource()).isNull();
        assertThat(record.getStatus()).isNull();
        assertThat(record.getSubmittedAt()).isNull();
        assertThat(record.getStartedAt()).isNull();
        assertThat(record.getFinishedAt()).isNull();
        assertThat(record.getWaitingTimeMs()).isZero();
        assertThat(record.getTurnaroundTimeMs()).isZero();
        assertThat(record.getAlgorithm()).isNull();
    }
}