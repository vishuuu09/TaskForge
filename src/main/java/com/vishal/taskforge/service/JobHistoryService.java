package com.vishal.taskforge.service;

import com.vishal.taskforge.model.Job;
import com.vishal.taskforge.model.JobRecord;
import com.vishal.taskforge.model.JobStatus;
import com.vishal.taskforge.repository.JobRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Persists completed job records to the job-history database (PostgreSQL in
 * production, H2 in tests).
 */
@Service
public class JobHistoryService {

    private final JobRepository jobRepository;

    public JobHistoryService(JobRepository jobRepository) {
        this.jobRepository = jobRepository;
    }

    @Transactional
    public void record(Job job, String algorithm) {
        JobRecord record = new JobRecord(
                job.getId(),
                job.getName(),
                job.getDurationMs(),
                job.getPriority(),
                job.getResource(),
                job.getStatus(),
                job.getSubmittedAt(),
                job.getStartedAt(),
                job.getFinishedAt(),
                job.waitingTimeMs(),
                job.turnaroundTimeMs(),
                algorithm
        );
        jobRepository.save(record);
    }
}
