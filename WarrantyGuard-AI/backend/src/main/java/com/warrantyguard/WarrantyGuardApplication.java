package com.warrantyguard;

import com.warrantyguard.config.AppProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

// @SpringBootApplication = component scan + auto-configuration + configuration class in one annotation
@SpringBootApplication
// Registers AppProperties so the "app.*" section of application.yml becomes a typed Java object
@EnableConfigurationProperties(AppProperties.class)
// Needed for the @Scheduled deadline-reminder job
@EnableScheduling
public class WarrantyGuardApplication {
    public static void main(String[] args) {
        // Starts the embedded Tomcat server and the Spring container
        SpringApplication.run(WarrantyGuardApplication.class, args);
    }
}
