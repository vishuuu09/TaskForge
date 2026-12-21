package com.vishal.taskforge.model;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests for the per-algorithm metrics registry: identity of cached entries,
 * snapshot contents, and the immutability of the returned map.
 */
class MetricsRegistryTest {

    @Test
    void getOrCreateReturnsTheSameInstanceForAnAlgorithm() {
        MetricsRegistry registry = new MetricsRegistry();

        Metrics first = registry.getOrCreate("fcfs");
        Metrics second = registry.getOrCreate("fcfs");

        assertThat(first).isSameAs(second);
        assertThat(first.getAlgorithm()).isEqualTo("fcfs");
        assertThat(registry.getAll()).containsOnlyKeys("fcfs");
        assertThat(registry.getAll().get("fcfs")).isSameAs(first);
    }

    @Test
    void getOrCreateCreatesSeparateEntriesPerAlgorithm() {
        MetricsRegistry registry = new MetricsRegistry();

        Metrics fcfs = registry.getOrCreate("fcfs");
        Metrics sjf = registry.getOrCreate("sjf");

        assertThat(fcfs).isNotSameAs(sjf);
        assertThat(registry.getAll()).hasSize(2);
        assertThat(registry.getAll()).containsKeys("fcfs", "sjf");
    }

    @Test
    void getAllReturnsAnImmutableSnapshot() {
        MetricsRegistry registry = new MetricsRegistry();
        registry.getOrCreate("fcfs");

        Map<String, Metrics> snapshot = registry.getAll();

        assertThat(snapshot).isNotNull().hasSize(1);
        assertThatThrownBy(() -> snapshot.put("sjf", new Metrics("sjf")))
                .isInstanceOf(UnsupportedOperationException.class);
    }
}