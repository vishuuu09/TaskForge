package com.vishal.taskforge.resource;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Exposes the shared {@link ResourceManager} and {@link com.vishal.taskforge.resource.DeadlockDetector}
 * as Spring beans.
 */
@Configuration
public class ResourceConfig {

    @Bean
    public ResourceManager resourceManager() {
        return new ResourceManager();
    }

    @Bean
    public DeadlockDetector deadlockDetector() {
        return new DeadlockDetector();
    }
}
