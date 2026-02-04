package com.fnb.tracking;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class ProjectTrackingApplication {
    
    private static final Logger logger = LoggerFactory.getLogger(ProjectTrackingApplication.class);
    
    public static void main(String[] args) {
        logger.error("==========================================");
        logger.error("=== PROJECT TRACKING APPLICATION STARTING ===");
        logger.error("==========================================");
        SpringApplication.run(ProjectTrackingApplication.class, args);
        logger.error("=== APPLICATION STARTED ===");
    }
}
