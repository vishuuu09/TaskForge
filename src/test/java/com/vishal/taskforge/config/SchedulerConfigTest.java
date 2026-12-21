package com.vishal.taskforge.config;

import com.vishal.taskforge.model.Job;
import com.vishal.taskforge.model.JobRecord;
import com.vishal.taskforge.repository.JobRepository;
import com.vishal.taskforge.resource.ResourceConfig;
import com.vishal.taskforge.scheduler.FcfsScheduler;
import com.vishal.taskforge.scheduler.PriorityAgingScheduler;
import com.vishal.taskforge.scheduler.RoundRobinScheduler;
import com.vishal.taskforge.scheduler.Scheduler;
import com.vishal.taskforge.scheduler.SjfScheduler;
import com.vishal.taskforge.service.JobHistoryService;
import com.vishal.taskforge.worker.WorkerPool;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * Tests for the Spring configuration: properties defaults, the scheduler map
 * and the worker pool built from it, plus the resource beans.
 *
 * <p>The runner builds a bare application context (no auto-configuration), so
 * the configuration properties are set through bean definitions rather than
 * through property placeholders; this keeps the wiring itself under test
 * without depending on Boot's property binding in a minimal context.
 */
class SchedulerConfigTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner();

    @TestConfiguration
    static class TestBeans {
        @Bean
        JobRepository jobRepository() {
            return mock(JobRepository.class);
        }

        @Bean
        JobHistoryService jobHistoryService(JobRepository jobRepository) {
            return new JobHistoryService(jobRepository);
        }
    }

    @Configuration
    static class CustomProperties {
        @Bean
        @Primary
        SchedulerConfig.SchedulerProperties customSchedulerProperties() {
            SchedulerConfig.SchedulerProperties props = new SchedulerConfig.SchedulerProperties();
            props.setDefaultAlgorithm("priority");
            props.setPoolSize(2);
            props.setVirtualThreads(true);
            return props;
        }
    }

    private ApplicationContextRunner fullContext() {
        return runner.withUserConfiguration(SchedulerConfig.class, ResourceConfig.class, TestBeans.class);
    }

    @Test
    void schedulerPropertiesDefaultToFcfsWithFourWorkers() {
        fullContext().run(context -> {
            SchedulerConfig.SchedulerProperties props = context.getBean(SchedulerConfig.SchedulerProperties.class);
            assertThat(props.getDefaultAlgorithm()).isEqualTo("fcfs");
            assertThat(props.getPoolSize()).isEqualTo(4);
            assertThat(props.isVirtualThreads()).isFalse();
        });
    }

    @Test
    void schedulerMapContainsAllAlgorithmsWithCorrectTypes() {
        fullContext().run(context -> {
            Map<String, Scheduler> schedulers = context.getBean("schedulers", Map.class);
            assertThat(schedulers).containsKey("fcfs")
                    .containsKey("sjf")
                    .containsKey("priority")
                    .containsKey("round-robin");
            assertThat(schedulers.get("fcfs")).isInstanceOf(FcfsScheduler.class);
            assertThat(schedulers.get("sjf")).isInstanceOf(SjfScheduler.class);
            assertThat(schedulers.get("priority")).isInstanceOf(PriorityAgingScheduler.class);
            assertThat(schedulers.get("round-robin")).isInstanceOf(RoundRobinScheduler.class);
            assertThat(((RoundRobinScheduler) schedulers.get("round-robin")).getTimeQuantumMs())
                    .isEqualTo(100);
        });
    }

    @Test
    void activeAlgorithmStartsAtTheConfiguredDefault() {
        runner.withUserConfiguration(SchedulerConfig.class, ResourceConfig.class, TestBeans.class, CustomProperties.class)
                .run(context -> {
                    assertThat(context.getBean(SchedulerConfig.SchedulerProperties.class).getDefaultAlgorithm())
                            .isEqualTo("priority");
                    assertThat(context.getBean(SchedulerConfig.ActiveAlgorithm.class).getValue())
                            .isEqualTo("priority");
                });
    }

    @Test
    void activeAlgorithmCanBeSwitched() {
        fullContext().run(context -> {
            SchedulerConfig.ActiveAlgorithm active =
                    context.getBean(SchedulerConfig.ActiveAlgorithm.class);
            active.setValue("round-robin");
            assertThat(active.getValue()).isEqualTo("round-robin");
        });
    }

    @Test
    void workerPoolIsBuiltFromPropertiesAndSchedulers() {
        runner.withUserConfiguration(SchedulerConfig.class, ResourceConfig.class, TestBeans.class, CustomProperties.class)
                .run(context -> {
                    WorkerPool pool = context.getBean(WorkerPool.class);
                    pool.start();
                    try {
                        assertThat(pool.getQueueSize()).isZero();
                        assertThat(pool.getActiveCount()).isZero();

                        // Three jobs on a pool of two: all must still complete,
                        // and each must be recorded through the injected history service.
                        CompletableFuture<Void> first = pool.submit(new Job("one", 50, 1, ""));
                        CompletableFuture<Void> second = pool.submit(new Job("two", 50, 1, ""));
                        CompletableFuture<Void> third = pool.submit(new Job("three", 50, 1, ""));
                        CompletableFuture.allOf(first, second, third).get(5, TimeUnit.SECONDS);

                        assertThat(pool.getQueueSize()).isZero();
                        assertThat(pool.getActiveCount()).isZero();
                        verify(context.getBean(JobRepository.class), times(3))
                                .save(any(com.vishal.taskforge.model.JobRecord.class));
                    } finally {
                        pool.shutdown();
                    }
                });
    }

    @Test
    void resourceBeansAreProvidedAndIndependent() {
        runner.withUserConfiguration(ResourceConfig.class).run(context -> {
            com.vishal.taskforge.resource.ResourceManager rm =
                    context.getBean(com.vishal.taskforge.resource.ResourceManager.class);
            assertThat(rm.acquire("jobA", "R1", 1000)).isTrue();
            assertThat(rm.getHeldCount()).isEqualTo(1);
            assertThat(rm.detectDeadlock()).isFalse();
            rm.release("jobA", "R1");
            assertThat(rm.getHeldCount()).isZero();
        });
    }

    @Test
    void deadlockDetectorBeanIsUsable() {
        runner.withUserConfiguration(ResourceConfig.class).run(context -> {
            com.vishal.taskforge.resource.DeadlockDetector detector =
                    context.getBean(com.vishal.taskforge.resource.DeadlockDetector.class);
            assertThat(detector.hasCycle(Map.of("R1", "A", "R2", "B"), Map.of("A", "R2", "B", "R1"))).isTrue();
        });
    }
}