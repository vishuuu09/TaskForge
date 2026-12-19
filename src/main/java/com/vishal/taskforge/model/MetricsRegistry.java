package com.vishal.taskforge.model;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Registry of per-algorithm {@link Metrics}. The dashboard and benchmark
 * read live statistics from here.
 */
public class MetricsRegistry {

    private final Map<String, Metrics> metrics = new ConcurrentHashMap<>();

    public Metrics getOrCreate(String algorithm) {
        return metrics.computeIfAbsent(algorithm, Metrics::new);
    }

    public Map<String, Metrics> getAll() {
        return Map.copyOf(metrics);
    }
}
