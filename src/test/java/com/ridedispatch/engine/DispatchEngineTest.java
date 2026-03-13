package com.ridedispatch.engine;

import com.ridedispatch.config.DispatchConfig;
import com.ridedispatch.service.LocationService;
import com.ridedispatch.service.LocationService.DriverLocation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DispatchEngineTest {

    @Mock
    private LocationService locationService;

    private DispatchConfig config;
    private DispatchEngine engine;

    @BeforeEach
    void setUp() {
        config = new DispatchConfig();
        config.setSearchRadiusKm(5.0);
        config.setMaxSearchRadiusKm(15.0);
        config.setMaxRetryAttempts(3);
        engine = new DispatchEngine(locationService, config);
    }

    @Test
    void findBestDriver_withNearbyDrivers_returnsNearest() {
        UUID driver1 = UUID.randomUUID();
        UUID driver2 = UUID.randomUUID();

        // Pre-sorted by distance (as Redis GEOSEARCH returns)
        List<DriverLocation> drivers = List.of(
                new DriverLocation(driver1, 37.7800, -122.4200, System.currentTimeMillis(), 0.57),
                new DriverLocation(driver2, 37.7900, -122.4300, System.currentTimeMillis(), 1.89)
        );

        when(locationService.findNearbyDrivers(anyDouble(), anyDouble(), anyDouble())).thenReturn(drivers);

        Optional<DispatchEngine.DriverMatch> match = engine.findBestDriver(37.7749, -122.4194, 1);

        assertTrue(match.isPresent());
        assertEquals(driver1, match.get().getDriverId());
    }

    @Test
    void findBestDriver_noDriversAvailable_returnsEmpty() {
        when(locationService.findNearbyDrivers(anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(Collections.emptyList());

        Optional<DispatchEngine.DriverMatch> match = engine.findBestDriver(37.7749, -122.4194, 1);

        assertTrue(match.isEmpty());
    }

    @Test
    void findBestDriver_expandsRadiusOnRetry() {
        UUID driver = UUID.randomUUID();
        List<DriverLocation> drivers = List.of(
                new DriverLocation(driver, 37.8000, -122.4500, System.currentTimeMillis(), 3.8)
        );

        // First attempt with small radius returns empty
        when(locationService.findNearbyDrivers(anyDouble(), anyDouble(), eq(5.0)))
                .thenReturn(Collections.emptyList());
        // Second attempt with expanded radius finds driver
        when(locationService.findNearbyDrivers(anyDouble(), anyDouble(), eq(7.5)))
                .thenReturn(drivers);

        Optional<DispatchEngine.DriverMatch> match1 = engine.findBestDriver(37.7749, -122.4194, 0);
        assertTrue(match1.isEmpty());

        Optional<DispatchEngine.DriverMatch> match2 = engine.findBestDriver(37.7749, -122.4194, 1);
        assertTrue(match2.isPresent());
    }

    @Test
    void estimateFare_returnsReasonableFare() {
        // ~5km ride
        double fare = engine.estimateFare(37.7749, -122.4194, 37.8100, -122.4194, 1.0);
        assertTrue(fare > 5 && fare < 25, "Fare should be reasonable, was: " + fare);
    }

    @Test
    void estimateFare_withSurge_isHigher() {
        double normalFare = engine.estimateFare(37.7749, -122.4194, 37.8100, -122.4194, 1.0);
        double surgeFare = engine.estimateFare(37.7749, -122.4194, 37.8100, -122.4194, 2.0);
        assertTrue(surgeFare > normalFare);
        assertEquals(normalFare * 2, surgeFare, 0.05);
    }
}
