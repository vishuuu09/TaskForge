package com.vishal.taskforge.resource;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for the cycle detector using synthetic wait-for graphs, including
 * acyclic chains, self-waits, shared suffixes (black-visit short-circuit), and
 * genuine two-node and three-node cycles.
 */
class DeadlockDetectorTest {

    private final DeadlockDetector detector = new DeadlockDetector();

    @Test
    void acyclicChainIsNotADeadlock() {
        Map<String, String> holder = new HashMap<>();
        holder.put("R1", "A");
        holder.put("R2", "B");
        holder.put("R3", "C");

        Map<String, String> waiter = new HashMap<>();
        waiter.put("A", "R2");
        waiter.put("B", "R3");
        // C waits for nothing.

        assertThat(detector.hasCycle(holder, waiter)).isFalse();
    }

    @Test
    void waiterOnUnheldResourceIsNotADeadlock() {
        Map<String, String> holder = new HashMap<>();
        holder.put("R1", "A");

        Map<String, String> waiter = new HashMap<>();
        waiter.put("A", "R2"); // R2 is held by nobody

        assertThat(detector.hasCycle(holder, waiter)).isFalse();
    }

    @Test
    void selfWaitOnOwnResourceIsNotADeadlock() {
        Map<String, String> holder = new HashMap<>();
        holder.put("R1", "A");

        Map<String, String> waiter = new HashMap<>();
        waiter.put("A", "R1"); // A waits for a resource it holds

        assertThat(detector.hasCycle(holder, waiter)).isFalse();
    }

    @Test
    void twoNodeCycleIsDetected() {
        Map<String, String> holder = new HashMap<>();
        holder.put("R1", "A");
        holder.put("R2", "B");

        Map<String, String> waiter = new HashMap<>();
        waiter.put("A", "R2");
        waiter.put("B", "R1");

        assertThat(detector.hasCycle(holder, waiter)).isTrue();
    }

    @Test
    void threeNodeCycleIsDetected() {
        Map<String, String> holder = new HashMap<>();
        holder.put("R1", "A");
        holder.put("R2", "B");
        holder.put("R3", "C");

        Map<String, String> waiter = new HashMap<>();
        waiter.put("A", "R2");
        waiter.put("B", "R3");
        waiter.put("C", "R1");

        assertThat(detector.hasCycle(holder, waiter)).isTrue();
    }

    @Test
    void blackNodeShortCircuitDoesNotReportFalseCycle() {
        // A -> B -> C, with C waiting on an unheld resource (chain terminates).
        // B is blackened while walking root A, so the later root B returns
        // false immediately from the black set instead of re-walking.
        Map<String, String> holder = new HashMap<>();
        holder.put("R1", "B");
        holder.put("R2", "C");

        Map<String, String> waiter = new HashMap<>();
        waiter.put("A", "R1");
        waiter.put("B", "R2");
        waiter.put("C", "R3"); // R3 unheld: chain terminates

        assertThat(detector.hasCycle(holder, waiter)).isFalse();
    }

    @Test
    void cycleWithExtraTailIsStillDetected() {
        Map<String, String> holder = new HashMap<>();
        holder.put("R1", "A");
        holder.put("R2", "B");
        holder.put("R3", "C");
        holder.put("R4", "D");

        Map<String, String> waiter = new HashMap<>();
        waiter.put("A", "R2");
        waiter.put("B", "R3");
        waiter.put("C", "R1");  // A -> B -> C -> A cycle
        waiter.put("D", "R2");  // D joins the cycle but is not its root

        assertThat(detector.hasCycle(holder, waiter)).isTrue();
    }
}