package com.ridedispatch.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConfigurationProperties(prefix = "rate-limit")
public class RateLimitConfig {

    private DriverLimits driver = new DriverLimits();
    private RiderLimits rider = new RiderLimits();

    @Data
    public static class DriverLimits {
        private int locationUpdatesPerSecond = 2;
    }

    @Data
    public static class RiderLimits {
        private int requestsPerMinute = 5;
    }
}
