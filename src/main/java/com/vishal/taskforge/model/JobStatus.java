package com.vishal.taskforge.model;

import java.time.Instant;

/**
 * The state a job can be in during its lifecycle.
 */
public enum JobStatus {
    QUEUED, RUNNING, COMPLETED, FAILED, CANCELLED
}
