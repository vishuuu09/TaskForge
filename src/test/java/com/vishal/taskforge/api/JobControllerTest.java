package com.vishal.taskforge.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vishal.taskforge.model.JobRecord;
import com.vishal.taskforge.model.JobStatus;
import com.vishal.taskforge.repository.JobRepository;
import com.vishal.taskforge.worker.WorkerPool;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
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
                .andExpect(jsonPath("$.algorithm").value("fcfs"));
    }

    @Test
    void submitMissingNameReturns400() throws Exception {
        mockMvc.perform(post("/jobs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("durationMs", 500))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void submitNonPositiveDurationReturns400() throws Exception {
        when(activeAlgorithm.getValue()).thenReturn("fcfs");

        mockMvc.perform(post("/jobs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("name", "x", "durationMs", 0))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void listSchedulersReturnsAvailable() throws Exception {
        when(schedulers.keySet()).thenReturn(java.util.Set.of("fcfs", "sjf", "priority", "round-robin"));
        when(activeAlgorithm.getValue()).thenReturn("fcfs");

        mockMvc.perform(get("/jobs/schedulers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").isArray());
    }
}
