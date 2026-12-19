package com.vishal.taskforge.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vishal.taskforge.config.SchedulerConfig.SchedulerProperties;
import com.vishal.taskforge.resource.ResourceManager;
import com.vishal.taskforge.service.JobHistoryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(BenchmarkController.class)
@Import(SchedulerProperties.class)
class BenchmarkControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private ResourceManager resourceManager;

    @MockBean
    private JobHistoryService historyService;

    @Test
    void benchmarkWithZeroJobsReturns400() throws Exception {
        mockMvc.perform(post("/benchmark")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("jobCount", 0))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void benchmarkWithInvalidDurationsReturns400() throws Exception {
        mockMvc.perform(post("/benchmark")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("jobCount", 5, "minDurationMs", 200, "maxDurationMs", 50))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void benchmarkRunsAllAlgorithms() throws Exception {
        mockMvc.perform(post("/benchmark")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("jobCount", 8, "minDurationMs", 1, "maxDurationMs", 5))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fcfs.jobsCompleted").value(8))
                .andExpect(jsonPath("$.sjf.jobsCompleted").value(8))
                .andExpect(jsonPath("$.priority.jobsCompleted").value(8))
                .andExpect(jsonPath("$.round-robin.jobsCompleted").value(8));
    }
}
