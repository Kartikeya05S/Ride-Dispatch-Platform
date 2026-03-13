package com.ridedispatch.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConfigurationProperties(prefix = "dispatch")
public class DispatchConfig {
    private double searchRadiusKm = 5.0;
    private double maxSearchRadiusKm = 15.0;
    private int maxRetryAttempts = 3;
    private long retryDelayMs = 2000;
    private double surgeThreshold = 0.8;
}
