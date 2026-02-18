package com.fnb.tracking;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Main Spring Boot Application Entry Point
 * 
 * This is the root application class that starts the entire application.
 * It enables Spring Boot auto-configuration and scheduled tasks for background processing.
 * 
 * @author Francis Kontoh
 * @version 1.0.1
 */
@SpringBootApplication
@EnableScheduling  // Enables scheduled tasks like email fetching
public class ProjectTrackingApplication {
    
    private static final Logger logger = LoggerFactory.getLogger(ProjectTrackingApplication.class);
    
    /**
     * Main method - Application entry point
     * 
     * Initializes and starts the Spring Boot application with all configured beans,
     * controllers, services, and scheduled tasks.
     * 
     * @param args Command line arguments (not currently used)
     */
    public static void main(String[] args) {
        logger.error("==========================================");
        logger.error("=== PROJECT TRACKING APPLICATION STARTING ===");
        logger.error("==========================================");
        
        // Start the Spring Boot application
        SpringApplication.run(ProjectTrackingApplication.class, args);
        
        logger.error("=== APPLICATION STARTED ===");
    }
}
