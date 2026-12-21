# TaskForge

A concurrent job scheduler with an OS-style monitoring dashboard.

**Tech stack:** Java 21 · Spring Boot 3.3.5 · Spring MVC · Spring Data JPA · Micrometer + Prometheus · H2 (tests) / PostgreSQL (prod) · Chart.js dashboard · Docker Compose · GitHub Actions CI

![CI](https://github.com/vishuuu09/taskforge/actions/workflows/ci.yml/badge.svg)

## Overview

TaskForge accepts jobs through a REST API, schedules them with a pluggable algorithm (FCFS, SJF, Priority with aging, or Round Robin), and runs them on a configurable worker pool (platform threads or Java 21 virtual threads). A resource manager guards shared resources with deadlock detection, and an HTML5 dashboard polls live metrics and job history.

## Architecture

```
┌─────────────────────────────────────────────────────────────────────┐
│                         HTML5 Dashboard                              │
│                 (Chart.js + vanilla JS, polls every 2s)             │
└──────────────────────────────┬──────────────────────────────────────┘
                               │ HTTP
┌──────────────────────────────▼──────────────────────────────────────┐
│                     Spring Boot 3 REST API                          │
│  POST /jobs   GET /jobs   GET /jobs/{id}    DELETE /jobs/{id}       │
│  GET /jobs/metrics   GET /jobs/schedulers   POST /jobs/schedulers/{n}│
│  POST /benchmark   GET /actuator/prometheus                         │
└──────────────────────────────┬──────────────────────────────────────┘
                               │
        ┌──────────────────────┼──────────────────────┐
        ▼                      ▼                      ▼
 ┌─────────┐            ┌───────────┐          ┌──────────┐
 │WorkerPool│            │ JobHistory │          │ Resource │
 │ (platform │            │ Service   │          │ Manager  │
 │  or VT)   │            │ (JPA)     │          │ locks +  │
 └─────────┘            └───────────┘          │ deadlock   │
        │                                     │ detection  │
        ▼                                     └────────────┘
 ┌─────────────────────────────────────────────────────────────────┐
 │ Pluggable Scheduler (FCFS / SJF / Priority+Aging / Round Robin) │
 └─────────────────────────────────────────────────────────────────┘
                               │
                               ▼
                    PostgreSQL (job history)
```

## How to run

### Locally (Maven wrapper, JDK 21)

```bash
./mvnw spring-boot:run
```

The app starts on `http://localhost:8090` by default (configurable via `server.port` in `application.properties`). Open the dashboard at that URL.

The `application.properties` defaults target PostgreSQL on `localhost:5433` (configurable via `spring.datasource.url`). For a quick local run without a database, use the test profile:

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=test
```

### With Docker Compose

```bash
docker compose up --build
```

Services:

| Service | Port | Purpose |
|---------|------|---------|
| app | 8090 | TaskForge REST API + dashboard |
| db (PostgreSQL 16) | 5433 | Job history |
| prometheus | 9090 | Metrics scraping `/actuator/prometheus` |
| grafana | 3000 | Dashboards (admin / admin) |

## Tests

```bash
./mvnw test
```

80 tests across scheduler, worker-pool, deadlock, resource, controller, service, and model layers. JaCoCo enforces a 50% line-coverage minimum on `verify`; real results:

| Metric | Covered | Total | Percent |
|--------|---------|-------|---------|
| Line (overall) | 510 | 537 | 94.97% |
| Branch (overall) | 113 | 135 | 83.70% |
| Line (scheduler pkg) | 58 | 61 | 95.08% |
| Line (model pkg) | 35 | 36 | 97.22% |
| Line (worker pkg) | 100 | 118 | 84.75% |
| Line (resource pkg) | 67 | 67 | 100.00% |

```bash
./mvnw verify
```

## Benchmarks

Run the benchmark endpoint to compare all four algorithms on the same workload:

```bash
curl -X POST http://localhost:8090/benchmark \
  -H "Content-Type: application/json" \
  -d '{"jobCount": 100, "minDurationMs": 50, "maxDurationMs": 200}'
```

Results measured on this machine (JDK 21.0.2, Windows 11, 4 platform worker threads, seeded workload — identical job durations/priorities per algorithm):

| Algorithm   | Jobs | Completed | Failed | Avg wait (ms) | Avg turnaround (ms) | Throughput (jobs/s) |
|-------------|------|-----------|--------|---------------|---------------------|---------------------|
| FCFS        | 100  | 100       | 0      | 1625.83       | 1749.87             | 29.58               |
| SJF         | 100  | 100       | 0      | **1251.33**   | **1375.48**         | 30.73               |
| Priority    | 100  | 100       | 0      | 1561.55       | 1685.73             | 30.67               |
| Round Robin | 100  | 100       | 0      | 1473.90       | 1598.12             | 31.22               |

SJF's lowest average wait matches scheduling theory: always running the shortest pending job minimizes mean waiting time. Total elapsed for all four runs: ~13.1s.

## API examples

### Submit a job

```bash
curl -X POST http://localhost:8090/jobs \
  -H "Content-Type: application/json" \
  -d '{"name": "backup", "durationMs": 500, "priority": 3, "resource": ""}'
```

Response: `201 Created` with `{ id, status, algorithm }`.

### List available schedulers

```bash
curl http://localhost:8090/jobs/schedulers
# {"available": ["fcfs", "sjf", "priority", "round-robin"], "active": "fcfs"}
```

### Switch active scheduler

```bash
curl -X POST http://localhost:8090/jobs/schedulers/priority
# {"active": "priority"}
```

### Get job status

```bash
curl http://localhost:8090/jobs/<job-id>
# {"id": "...", "status": "COMPLETED", "algorithm": "fcfs",
#  "waitingTimeMs": 12, "turnaroundTimeMs": 512}
```

### Cancel a job

```bash
curl -X DELETE http://localhost:8090/jobs/<job-id>
# 204 No Content
```

### Live metrics

```bash
curl http://localhost:8090/jobs/metrics
# {"byAlgorithm": {"fcfs": 4}, "total": 4, "queueSize": 0, "active": 0}
```

### Prometheus

```bash
curl http://localhost:8090/actuator/prometheus
```

## Design decisions

- **Pluggable schedulers** implement a `Scheduler` interface (`submit` / `next` / `queueSize` / `remove`). All scheduler classes are thread-safe (`synchronized`) because multiple worker threads poll concurrently.
- **Worker pool** is backed by either a fixed platform-thread pool or `Executors.newVirtualThreadPerTaskExecutor()`. Job bodies run on the common fork-join pool so worker threads that block on `future.get()` never deadlock the async task.
- **Timeouts:** each job gets `durationMs + 2000ms` to complete; on timeout the job is marked FAILED and deadlock detection is triggered.
- **Cancellation:** `DELETE /jobs/{id}` removes queued jobs from the scheduler queue and interrupts running futures, marking the job CANCELLED.
- **Resource manager:** per-resource `ReentrantLock` with `tryLock` timeout; a wait-for graph DFS detects deadlocks and fails the youngest job in the cycle.
- **Deadlock detector:** DFS cycle detection on the wait-for graph (`DeadlockDetector`) with youngest-job-fail strategy.
- **Metrics:** `MetricsRegistry` holds per-algorithm `Metrics` (submissions, completions, failures, avg wait/turnaround). Throughput metrics use a sliding window for real-time accuracy. Exposed via `/jobs/metrics` and `/actuator/prometheus`.
- **Ports** (8090/5433/9090/3000) are used by app/db/prometheus/grafana respectively.

## Dashboard

The HTML5 dashboard at `/` shows live stats (queue size, active jobs, completed/failed counts), a job-history table with cancel buttons, an algorithm-switcher, and a Chart.js bar chart of average wait by algorithm. It polls the backend every 2–5 seconds.

![Dashboard placeholder](docs/dashboard-screenshot.png)

## CI

GitHub Actions builds with the Maven wrapper, runs the full test suite, and enforces JaCoCo coverage on every push and PR:

[![CI](https://github.com/vishuuu09/taskforge/actions/workflows/ci.yml/badge.svg)](https://github.com/vishuuu09/taskforge/actions)

## Built with AI-assisted development (Claude Code)

This project was developed with AI-assisted development using Claude Code. The generated code was reviewed and tested by the author before being committed.

## License

MIT
