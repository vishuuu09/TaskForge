package com.vishal.taskforge.repository;

import com.vishal.taskforge.model.JobRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Persists job history so completed jobs survive restarts and can be queried
 * for the dashboard history view.
 */
@Repository
public interface JobRepository extends JpaRepository<JobRecord, Long> {
    List<JobRecord> findByAlgorithm(String algorithm);
    List<JobRecord> findByStatusOrderBySubmittedAtDesc(com.vishal.taskforge.model.JobStatus status);
    long countByAlgorithm(String algorithm);
}
