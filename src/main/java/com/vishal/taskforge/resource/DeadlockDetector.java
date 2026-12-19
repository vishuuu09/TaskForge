package com.vishal.taskforge.resource;

import java.util.Map;
import java.util.Set;
import java.util.HashSet;

/**
 * Detects deadlocks by checking for cycles in a wait-for graph.
 *
 * <p>Nodes are jobs and resources. An edge jobId &rarr; resource means the job
 * is waiting for that resource; an edge resource &rarr; jobId means the job
 * holds the resource. A cycle in this graph is a deadlock.
 */
public class DeadlockDetector {

    /**
     * Returns true if the wait-for graph described by {@code holder}
     * (resource -> job that holds it) and {@code waiter} (job -> resource it
     * waits for) contains a cycle.
     */
    public boolean hasCycle(Map<String, String> holder, Map<String, String> waiter) {
        // Build adjacency: job -> next job it indirectly waits for.
        // job A waits for resource R; resource R is held by job B; so A -> B.
        Set<String> white = new HashSet<>(waiter.keySet());
        Set<String> gray = new HashSet<>();
        Set<String> black = new HashSet<>();

        for (String job : waiter.keySet()) {
            if (dfs(job, holder, waiter, white, gray, black)) {
                return true;
            }
        }
        return false;
    }

    private boolean dfs(String job,
                        Map<String, String> holder,
                        Map<String, String> waiter,
                        Set<String> white,
                        Set<String> gray,
                        Set<String> black) {
        if (black.contains(job)) return false;
        if (gray.contains(job)) return true; // back-edge = cycle

        String resource = waiter.get(job);
        if (resource == null) {
            black.add(job);
            white.remove(job);
            return false;
        }

        white.remove(job);
        gray.add(job);

        // Who holds the resource we are waiting for?
        String heldBy = holder.get(resource);
        boolean cycle = false;
        if (heldBy != null && !heldBy.equals(job)) {
            cycle = dfs(heldBy, holder, waiter, white, gray, black);
        }

        gray.remove(job);
        black.add(job);
        return cycle;
    }
}
