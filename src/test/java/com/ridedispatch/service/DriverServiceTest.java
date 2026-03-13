package com.ridedispatch.service;

import com.ridedispatch.dto.DriverRegistrationRequest;
import com.ridedispatch.dto.LocationUpdateRequest;
import com.ridedispatch.dto.StatusUpdateRequest;
import com.ridedispatch.model.Driver;
import com.ridedispatch.model.Driver.DriverStatus;
import com.ridedispatch.repository.DriverRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import com.ridedispatch.exception.ResourceNotFoundException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DriverServiceTest {

    @Mock private DriverRepository driverRepository;
    @Mock private LocationService locationService;
    @Mock private GeohashIndexService geohashIndexService;

    private DriverService driverService;

    @BeforeEach
    void setUp() {
        driverService = new DriverService(driverRepository, locationService, geohashIndexService);
    }

    @Test
    void register_createsDriverOffline() {
        when(driverRepository.save(any(Driver.class))).thenAnswer(inv -> {
            Driver d = inv.getArgument(0);
            d.setId(UUID.randomUUID());
            return d;
        });

        DriverRegistrationRequest request = new DriverRegistrationRequest();
        request.setName("Test Driver");
        request.setEmail("test@driver.com");
        request.setPhone("555-0001");
        request.setLicensePlate("TEST-123");

        Driver driver = driverService.register(request);

        assertNotNull(driver.getId());
        assertEquals("Test Driver", driver.getName());
        assertEquals(DriverStatus.OFFLINE, driver.getStatus());
    }

    @Test
    void updateLocation_onlineDriver_updatesRedis() {
        UUID driverId = UUID.randomUUID();
        Driver driver = Driver.builder()
                .id(driverId).name("Test").email("t@t.com")
                .status(DriverStatus.ONLINE)
                .latitude(37.77).longitude(-122.42)
                .build();

        when(driverRepository.findById(driverId)).thenReturn(Optional.of(driver));
        when(driverRepository.save(any(Driver.class))).thenAnswer(inv -> inv.getArgument(0));

        LocationUpdateRequest request = new LocationUpdateRequest();
        request.setDriverId(driverId);
        request.setLatitude(37.78);
        request.setLongitude(-122.43);

        driverService.updateLocation(request);

        verify(locationService).updateLocation(driverId, 37.78, -122.43);
    }

    @Test
    void updateStatus_toOffline_removesFromRedis() {
        UUID driverId = UUID.randomUUID();
        Driver driver = Driver.builder()
                .id(driverId).name("Test").email("t@t.com")
                .status(DriverStatus.ONLINE)
                .build();

        when(driverRepository.findById(driverId)).thenReturn(Optional.of(driver));
        when(driverRepository.save(any(Driver.class))).thenAnswer(inv -> inv.getArgument(0));

        StatusUpdateRequest request = new StatusUpdateRequest();
        request.setDriverId(driverId);
        request.setStatus("OFFLINE");

        driverService.updateStatus(request);

        verify(locationService).removeLocation(driverId);
    }

    @Test
    void markBusy_removesFromLocationIndex() {
        UUID driverId = UUID.randomUUID();
        Driver driver = Driver.builder()
                .id(driverId).name("Test").email("t@t.com")
                .status(DriverStatus.ONLINE)
                .build();

        when(driverRepository.findById(driverId)).thenReturn(Optional.of(driver));
        when(driverRepository.save(any(Driver.class))).thenAnswer(inv -> inv.getArgument(0));

        driverService.markBusy(driverId);

        verify(locationService).removeLocation(driverId);
    }

    @Test
    void getDriver_notFound_throws() {
        when(driverRepository.findById(any())).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> driverService.getDriver(UUID.randomUUID()));
    }
}
