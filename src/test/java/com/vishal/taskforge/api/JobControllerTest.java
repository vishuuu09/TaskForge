package com.vishal.taskforge.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vishal.taskforge.model.JobRecord;
import com.vishal.taskforge.model.JobStatus;
import com.vishal.taskforge.repository.JobRepository;
import com.vishal.taskforge.worker.WorkerPool;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(JobController.class)
class JobControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private WorkerPool workerPool;

    @MockBean
    private JobRepository jobRepository;

    @MockBean
    private com.vishal.taskforge.config.SchedulerConfig.ActiveAlgorithm activeAlgorithm;

    @MockBean
    private java.util.Map<String, com.vishal.taskforge.scheduler.Scheduler> schedulers;

    @Test
    void submitValidJobReturnsCreated() throws Exception {
        when(activeAlgorithm.getValue()).thenReturn("fcfs");

        mockMvc.perform(post("/jobs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("name", "backup", "durationMs", 500, "priority", 3))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.algorithm").value("fcfs"))
                .andExpect(jsonPath("$.status").value("QUEUED"));
    }

    @Test
    void submitMissingNameReturns400() throws Exception {
        mockMvc.perform(post("/jobs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("durationMs", 500))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("name is required"));
    }

    @Test
    void submitBlankNameReturns400() throws Exception {
        mockMvc.perform(post("/jobs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("name", "   ", "durationMs", 500))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("name is required"));
    }

    @Test
    void submitNonPositiveDurationReturns400() throws Exception {
        when(activeAlgorithm.getValue()).thenReturn("fcfs");

        mockMvc.perform(post("/jobs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("name", "x", "durationMs", 0))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("durationMs must be positive"));
    }

    @Test
    void submitNegativePriorityReturns400() throws Exception {
        mockMvc.perform(post("/jobs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("name", "x", "durationMs", 100, "priority", -1))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("priority must be non-negative"));
    }

    @Test
    void submitPersistsJobAndReturnsItsId() throws Exception {
        when(activeAlgorithm.getValue()).thenReturn("sjf");

        mockMvc.perform(post("/jobs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("name", "parse-logs", "durationMs", 250,
                                       "priority", 2, "resource", "db"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.algorithm").value("sjf"))
                .andExpect(jsonPath("$.status").value("QUEUED"));

        verify(workerPool).submit(any(com.vishal.taskforge.model.Job.class));
    }

    @Test
    void getStatusReturns404WhenJobIsUnknown() throws Exception {
        when(jobRepository.findAll()).thenReturn(List.of());

        mockMvc.perform(get("/jobs/missing"))
                .andExpect(status().isNotFound());
    }

    @Test
    void getStatusReturnsRecordedJobFields() throws Exception {
        JobRecord record = new JobRecord("job-1", "cleanup", 1000, 1, "db",
                JobStatus.COMPLETED,
                java.time.Instant.parse("2024-01-01T00:00:00Z"),
                java.time.Instant.parse("2024-01-01T00:00:01Z"),
                java.time.Instant.parse("2024-01-01T00:00:02Z"),
                1000, 2000, "fcfs");
        when(jobRepository.findAll()).thenReturn(List.of(record));

        mockMvc.perform(get("/jobs/job-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("job-1"))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.algorithm").value("fcfs"))
                .andExpect(jsonPath("$.waitingTimeMs").value(1000))
                .andExpect(jsonPath("$.turnaroundTimeMs").value(2000));
    }

    @Test
    void deleteReturns204AndCancelsJob() throws Exception {
        mockMvc.perform(delete("/jobs/job-1"))
                .andExpect(status().isNoContent());

        verify(workerPool).cancel("job-1");
    }

    @Test
    void historyReturnsRepositoryRecords() throws Exception {
        JobRecord record = new JobRecord("job-2", "migrate", 500, 0, null,
                JobStatus.FAILED,
                java.time.Instant.parse("2024-01-02T00:00:00Z"),
                null,
                java.time.Instant.parse("2024-01-02T00:00:01Z"),
                1000, 1500, "sjf");
        when(jobRepository.findAll()).thenReturn(List.of(record));

        mockMvc.perform(get("/jobs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].jobId").value("job-2"))
                .andExpect(jsonPath("$[0].algorithm").value("sjf"));
    }

    @Test
    void metricsAggregatesRepositoryRecordsAndPoolState() throws Exception {
        JobRecord first = new JobRecord("job-3", "a", 100, 0, null, JobStatus.COMPLETED,
                java.time.Instant.parse("2024-01-03T00:00:00Z"),
                java.time.Instant.parse("2024-01-03T00:00:00Z"),
                java.time.Instant.parse("2024-01-03T00:00:01Z"),
                0, 1000, "fcfs");
        JobRecord second = new JobRecord("job-4", "b", 200, 0, null, JobStatus.COMPLETED,
                java.time.Instant.parse("2024-01-03T00:00:01Z"),
                java.time.Instant.parse("2024-01-03T00:00:01Z"),
                java.time.Instant.parse("2024-01-03T00:00:02Z"),
                0, 1500, "sjf");
        when(jobRepository.findAll()).thenReturn(List.of(first, second));
        when(workerPool.getQueueSize()).thenReturn(3);
        when(workerPool.getActiveCount()).thenReturn(2);

        mockMvc.perform(get("/jobs/metrics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.queueSize").value(3))
                .andExpect(jsonPath("$.active").value(2))
                .andExpect(jsonPath("$.byAlgorithm.fcfs").value(1))
                .andExpect(jsonPath("$.byAlgorithm.sjf").value(1));
    }

    @Test
    void metricsWithEmptyHistoryShowsZeroes() throws Exception {
        when(jobRepository.findAll()).thenReturn(List.of());
        when(workerPool.getQueueSize()).thenReturn(0);
        when(workerPool.getActiveCount()).thenReturn(0);

        mockMvc.perform(get("/jobs/metrics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.byAlgorithm").isEmpty());
    }

    @Test
    void switchSchedulerSetsActiveAlgorithm() throws Exception {
        when(schedulers.containsKey("sjf")).thenReturn(true);

        mockMvc.perform(post("/jobs/schedulers/sjf"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value("sjf"));

        verify(activeAlgorithm).setValue("sjf");
    }

    @Test
    void switchSchedulerUnknownReturns400AndDoesNotChangeAlgorithm() throws Exception {
        when(schedulers.containsKey("nope")).thenReturn(false);

        mockMvc.perform(post("/jobs/schedulers/nope"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("unknown scheduler: nope"));

        verify(activeAlgorithm, never()).setValue(org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void listSchedulersReturnsAvailable() throws Exception {
        when(schedulers.keySet()).thenReturn(
                java.util.Set.of("fcfs", "sjf", "priority", "round-robin"));
        when(activeAlgorithm.getValue()).thenReturn("fcfs");

        mockMvc.perform(get("/jobs/schedulers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value("fcfs"))
                .andExpect(jsonPath("$.available.length()").value(4))
                .andExpect(jsonPath("$.available[?(@ == 'round-robin')]").exists());
    }

    @Test
    void submitWithNullResourceIsAccepted() throws Exception {
        when(activeAlgorithm.getValue()).thenReturn("round-robin");

        mockMvc.perform(post("/jobs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("name", "no-resource", "durationMs", 10))))
                .andExpect(status().isCreated());
    }
}