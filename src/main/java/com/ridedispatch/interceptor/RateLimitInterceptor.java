package com.ridedispatch.interceptor;

import com.ridedispatch.config.RateLimitConfig;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-user token bucket rate limiter.
 * - /drivers/location: limited per client IP (high-frequency location pings)
 * - /rides/request:    limited per client IP (prevent request flooding)
 *
 * In production, replace IP-based keying with auth token / user ID.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RateLimitInterceptor implements HandlerInterceptor {

    private final RateLimitConfig config;
    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response,
                             Object handler) throws Exception {
        String path = request.getRequestURI();
        String key = resolveKey(request, path);

        if (key == null) {
            return true; // no rate limit for this endpoint
        }

        Bucket bucket = buckets.computeIfAbsent(key, k -> createBucket(path));
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);

        if (probe.isConsumed()) {
            response.setHeader("X-Rate-Limit-Remaining",
                    String.valueOf(probe.getRemainingTokens()));
            return true;
        }

        log.warn("Rate limit exceeded for key={} on {}", key, path);
        long retryAfterNanos = probe.getNanosToWaitForRefill();
        long retryAfterSeconds = Math.max(1, retryAfterNanos / 1_000_000_000);

        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setContentType("application/json");
        response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
        response.setHeader("X-Rate-Limit-Remaining", "0");
        response.getWriter().write(
                "{\"success\":false,\"message\":\"Rate limit exceeded. Please try again later.\"}");

        return false;
    }

    private String resolveKey(HttpServletRequest request, String path) {
        if (path.equals("/drivers/location")) {
            return "driver-loc:" + request.getRemoteAddr();
        }
        if (path.equals("/rides/request")) {
            return "rider-req:" + request.getRemoteAddr();
        }
        return null;
    }

    private Bucket createBucket(String path) {
        if (path.equals("/drivers/location")) {
            return Bucket.builder()
                    .addLimit(Bandwidth.builder()
                            .capacity(config.getDriver().getLocationUpdatesPerSecond())
                            .refillGreedy(config.getDriver().getLocationUpdatesPerSecond(),
                                    Duration.ofSeconds(1))
                            .build())
                    .build();
        }
        // /rides/request
        return Bucket.builder()
                .addLimit(Bandwidth.builder()
                        .capacity(config.getRider().getRequestsPerMinute())
                        .refillGreedy(config.getRider().getRequestsPerMinute(),
                                Duration.ofMinutes(1))
                        .build())
                .build();
    }
}
