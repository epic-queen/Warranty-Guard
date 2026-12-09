package com.warrantyguard.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Typed view of the "app" section in application.yml. Lombok @Data generates getters/setters. */
@Data
@ConfigurationProperties(prefix = "app")
public class AppProperties {
    private Jwt jwt = new Jwt();
    private Cors cors = new Cors();
    private Storage storage = new Storage();
    private Ocr ocr = new Ocr();
    private Ai ai = new Ai();
    private Mail mail = new Mail();
    private Dev dev = new Dev();
    private Seed seed = new Seed();
    private Fraud fraud = new Fraud();

    @Data public static class Jwt { private String secret; private long expirationMinutes = 60; }
    @Data public static class Cors { private List<String> allowedOrigins = List.of("http://localhost:5173"); }
    @Data public static class Storage { private String dir = "./uploads"; }
    @Data public static class Ocr { private boolean enabled = true; private String tessdataPath = ""; private String language = "eng"; }
    @Data public static class Ai { private boolean enabled = false; }
    @Data public static class Mail { private boolean enabled = false; private String from = "no-reply@warrantyguard.local"; }
    @Data public static class Dev { private boolean returnResetToken = true; }
    @Data public static class Seed { private boolean enabled = true; private boolean demoData = true; private String password = "ChangeMe@123"; }

    /** Thresholds and weights that drive the rule engine - all configurable without code changes. */
    @Data
    public static class Fraud {
        private int frequencyThreshold = 3;
        private int frequencyWindowDays = 365;
        private double amountStdDevFactor = 2.0;
        private int photoHashDistance = 5;
        private int serviceCenterThreshold = 5;
        private int coordinatedWindowDays = 30;
        private int coordinatedMinClaims = 3;
        private int highRiskThreshold = 50;
        private Map<String, Integer> weights = new HashMap<>();
    }
}
