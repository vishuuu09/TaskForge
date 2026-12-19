package com.vishal.taskforge.api;

import com.vishal.taskforge.model.Job;
import com.vishal.taskforge.model.JobRecord;
import com.vishal.taskforge.model.JobStatus;
import com.vishal.taskforge.model.Metrics;
import com.vishal.taskforge.repository.JobRepository;
import com.vishal.taskforge.worker.WorkerPool;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Job submission and lifecycle API.
 *
 * <p>POST   /jobs                - submit a new job
 * GET    /jobs                  - list recent job history
 * GET    /jobs/{id}             - get a job's status
 * DELETE /jobs/{id}             - cancel a running job
 * GET    /metrics               - per-algorithm metrics
 * GET    /schedulers            - list available schedulers
 * POST   /schedulers/{name}     - switch the active scheduler
 */
@RestController
@RequestMapping("/jobs")
public class JobController {

    private final WorkerPool workerPool;
    private final JobRepository jobRepository;
    private final com.vishal.taskforge.config.SchedulerConfig.ActiveAlgorithm activeAlgorithm;
    private final java.util.Map<String, com.vishal.taskforge.scheduler.Scheduler> schedulers;

    public JobController(WorkerPool workerPool,
                         JobRepository jobRepository,
                         com.vishal.taskforge.config.SchedulerConfig.ActiveAlgorithm activeAlgorithm,
                         java.util.Map<String, com.vishal.taskforge.scheduler.Scheduler> schedulers) {
        this.workerPool = workerPool;
        this.jobRepository = jobRepository;
        this.activeAlgorithm = activeAlgorithm;
        this.schedulers = schedulers;
    }

    public record JobRequest(String name, long durationMs, int priority, String resource) {}

    @PostMapping
    public ResponseEntity<Map<String, Object>> submit(@RequestBody JobRequest request) {
        if (request.name == null || request.name.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "name is required"));
        }
        if (request.durationMs <= 0) {
            return ResponseEntity.badRequest().body(Map.of("error", "durationMs must be positive"));
        }
        if (request.priority < 0) {
            return ResponseEntity.badRequest().body(Map.of("error", "priority must be non-negative"));
        }

        Job job = new Job(request.name, request.durationMs, request.priority, request.resource);
        workerPool.submit(job);

        Map<String, Object> body = new HashMap<>();
        body.put("id", job.getId());
        body.put("status", job.getStatus());
        body.put("algorithm", activeAlgorithm.getValue());
        return ResponseEntity.created(URI.create("/jobs/" + job.getId())).body(body);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Map<String, Object>> getStatus(@PathVariable String id) {
        List<JobRecord> history = jobRepository.findAll().stream()
                .filter(r -> id.equals(r.getJobId()))
                .toList();
        if (history.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        JobRecord r = history.get(0);
        Map<String, Object> body = new HashMap<>();
        body.put("id", r.getJobId());
        body.put("status", r.getStatus());
        body.put("algorithm", r.getAlgorithm());
        body.put("waitingTimeMs", r.getWaitingTimeMs());
        body.put("turnaroundTimeMs", r.getTurnaroundTimeMs());
        return ResponseEntity.ok(body);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> cancel(@PathVariable String id) {
        workerPool.cancel(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping
    public ResponseEntity<List<JobRecord>> history() {
        return ResponseEntity.ok(jobRepository.findAll());
    }

    @GetMapping("/metrics")
    public ResponseEntity<Map<String, Object>> metrics() {
        // Aggregate from the repository (best-effort live view).
        List<JobRecord> all = jobRepository.findAll();
        Map<String, Object> result = new HashMap<>();
        Map<String, Long> byAlgo = new HashMap<>();
        for (JobRecord r : all) {
            byAlgo.merge(r.getAlgorithm(), 1L, Long::sum);
        }
        result.put("byAlgorithm", byAlgo);
        result.put("total", all.size());
        result.put("queueSize", workerPool.getQueueSize());
        result.put("active", workerPool.getActiveCount());
        return ResponseEntity.ok(result);
    }

    @GetMapping("/schedulers")
    public ResponseEntity<Map<String, Object>> listSchedulers() {
        Map<String, Object> body = new HashMap<>();
        body.put("available", schedulers.keySet());
        body.put("active", activeAlgorithm.getValue());
        return ResponseEntity.ok(body);
    }

    @PostMapping("/schedulers/{name}")
    public ResponseEntity<Map<String, Object>> switchScheduler(@PathVariable String name) {
        if (!schedulers.containsKey(name)) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("error", "unknown scheduler: " + name));
        }
        activeAlgorithm.setValue(name);
        return ResponseEntity.ok(Map.of("active", name));
    }
}
