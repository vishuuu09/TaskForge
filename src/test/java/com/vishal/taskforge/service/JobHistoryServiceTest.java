package com.vishal.taskforge.service;

import com.vishal.taskforge.model.Job;
import com.vishal.taskforge.model.JobRecord;
import com.vishal.taskforge.repository.JobRepository;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * Tests for {@link JobHistoryService}: every field of the job must be carried
 * into the persisted {@link JobRecord}, including derived waiting/turnaround
 * times and the supplied algorithm name.
 */
class JobHistoryServiceTest {

    private final JobRepository repository = mock(JobRepository.class);
    private final JobHistoryService service = new JobHistoryService(repository);

    @Test
    void recordPersistsEveryFieldOfTheCompletedJob() {
        Job job = new Job("export-report", 250, 3, "db");
        job.start();
        job.complete();

        service.record(job, "fcfs");

        verify(repository).save(any(JobRecord.class));
        JobRecord saved = captureSavedJobRecord();
        assertThat(saved.getJobId()).isEqualTo(job.getId());
        assertThat(saved.getName()).isEqualTo("export-report");
        assertThat(saved.getDurationMs()).isEqualTo(250L);
        assertThat(saved.getPriority()).isEqualTo(3);
        assertThat(saved.getResource()).isEqualTo("db");
        assertThat(saved.getStatus()).isEqualTo(job.getStatus());
        assertThat(saved.getSubmittedAt()).isEqualTo(job.getSubmittedAt());
        assertThat(saved.getStartedAt()).isEqualTo(job.getStartedAt());
        assertThat(saved.getFinishedAt()).isEqualTo(job.getFinishedAt());
        assertThat(saved.getWaitingTimeMs()).isEqualTo(job.waitingTimeMs());
        assertThat(saved.getTurnaroundTimeMs()).isEqualTo(job.turnaroundTimeMs());
        assertThat(saved.getAlgorithm()).isEqualTo("fcfs");
    }

    @Test
    void recordPersistsAFailedJobWithItsFailureStatus() {
        Job job = new Job("slow-job", 5000, 9, "gpu");
        job.start();
        job.fail();

        service.record(job, "priority");

        JobRecord saved = captureSavedJobRecord();
        assertThat(saved.getStatus()).isEqualTo(com.vishal.taskforge.model.JobStatus.FAILED);
        assertThat(saved.getResource()).isEqualTo("gpu");
        assertThat(saved.getAlgorithm()).isEqualTo("priority");
        assertThat(saved.getFinishedAt()).isNotNull();
        assertThat(saved.getTurnaroundTimeMs()).isEqualTo(job.turnaroundTimeMs());
    }

    private JobRecord captureSavedJobRecord() {
        org.mockito.ArgumentCaptor<JobRecord> captor =
                org.mockito.ArgumentCaptor.forClass(JobRecord.class);
        verify(repository).save(captor.capture());
        return captor.getValue();
    }
}