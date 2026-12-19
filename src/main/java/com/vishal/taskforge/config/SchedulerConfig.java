package com.vishal.taskforge.config;

import com.vishal.taskforge.model.MetricsRegistry;
import com.vishal.taskforge.scheduler.FcfsScheduler;
import com.vishal.taskforge.service.JobHistoryService;
import com.vishal.taskforge.scheduler.PriorityAgingScheduler;
import com.vishal.taskforge.scheduler.RoundRobinScheduler;
import com.vishal.taskforge.scheduler.Scheduler;
import com.vishal.taskforge.scheduler.SjfScheduler;
import com.vishal.taskforge.worker.WorkerPool;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.HashMap;
import java.util.Map;

/**
 * Central configuration: one {@link Scheduler} instance per algorithm plus a
 * shared {@link WorkerPool}, {@link MetricsRegistry}, and resource manager.
 */
@Configuration
public class SchedulerConfig {

    @Bean
    @ConfigurationProperties(prefix = "taskforge.scheduler")
    public SchedulerProperties schedulerProperties() {
        return new SchedulerProperties();
    }

    /** Hold the active algorithm so the controller and workers agree. */
    @Bean
    public ActiveAlgorithm activeAlgorithm(SchedulerProperties props) {
        return new ActiveAlgorithm(props.getDefaultAlgorithm());
    }

    /** One scheduler per named algorithm. */
    @Bean
    public Map<String, Scheduler> schedulers() {
        Map<String, Scheduler> map = new HashMap<>();
        map.put("fcfs", new FcfsScheduler());
        map.put("sjf", new SjfScheduler());
        map.put("priority", new PriorityAgingScheduler());
        map.put("round-robin", new RoundRobinScheduler(100));
        return map;
    }

    /** Live per-algorithm metrics registry. */
    @Bean
    public MetricsRegistry metricsRegistry() {
        return new MetricsRegistry();
    }

    /** The worker pool used by all algorithms. */
    @Bean
    public WorkerPool workerPool(Map<String, Scheduler> schedulers,
                                 com.vishal.taskforge.resource.ResourceManager resourceManager,
                                 JobHistoryService historyService,
                                 MetricsRegistry metricsRegistry,
                                 SchedulerProperties props) {
        String algo = props.getDefaultAlgorithm();
        Scheduler scheduler = schedulers.get(algo);
        return new WorkerPool(scheduler, resourceManager, historyService, metricsRegistry,
                algo, props.getPoolSize(), props.isVirtualThreads());
    }

    public static class SchedulerProperties {
        private String defaultAlgorithm = "fcfs";
        private int poolSize = 4;
        private boolean virtualThreads = false;

        public String getDefaultAlgorithm() { return defaultAlgorithm; }
        public void setDefaultAlgorithm(String defaultAlgorithm) { this.defaultAlgorithm = defaultAlgorithm; }
        public int getPoolSize() { return poolSize; }
        public void setPoolSize(int poolSize) { this.poolSize = poolSize; }
        public boolean isVirtualThreads() { return virtualThreads; }
        public void setVirtualThreads(boolean virtualThreads) { this.virtualThreads = virtualThreads; }
    }

    public static class ActiveAlgorithm {
        private String value;
        public ActiveAlgorithm(String value) { this.value = value; }
        public String getValue() { return value; }
        public void setValue(String value) { this.value = value; }
    }
}
