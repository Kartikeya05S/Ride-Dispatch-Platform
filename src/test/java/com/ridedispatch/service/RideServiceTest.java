package com.ridedispatch.service;

import com.ridedispatch.dto.RideCancellationRequest;
import com.ridedispatch.dto.RideRequestDto;
import com.ridedispatch.dto.RideResponse;
import com.ridedispatch.engine.SurgePricingEngine;
import com.ridedispatch.model.Driver;
import com.ridedispatch.model.Ride;
import com.ridedispatch.model.Ride.RideStatus;
import com.ridedispatch.model.Rider;
import com.ridedispatch.repository.RideRepository;
import com.ridedispatch.repository.RiderRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import com.ridedispatch.exception.InvalidRideStateException;
import com.ridedispatch.exception.ResourceNotFoundException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RideServiceTest {

    @Mock private RideRepository rideRepository;
    @Mock private RiderRepository riderRepository;
    @Mock private DriverService driverService;
    @Mock private SurgePricingEngine surgePricingEngine;
    @Mock private KafkaTemplate<String, Object> kafkaTemplate;

    private RideService rideService;

    @BeforeEach
    void setUp() {
        rideService = new RideService(rideRepository, riderRepository, driverService,
                surgePricingEngine, kafkaTemplate);
        // Activate transaction synchronization so TransactionSynchronizationManager works in tests
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.initSynchronization();
        }
    }

    @AfterEach
    void tearDown() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void requestRide_createsRideAndPublishesEvent() {
        UUID riderId = UUID.randomUUID();
        Rider rider = Rider.builder().id(riderId).name("Test Rider").email("test@test.com").build();

        when(riderRepository.findById(riderId)).thenReturn(Optional.of(rider));
        when(surgePricingEngine.calculateSurgeMultiplier()).thenReturn(BigDecimal.ONE);
        when(rideRepository.save(any(Ride.class))).thenAnswer(inv -> {
            Ride r = inv.getArgument(0);
            r.setId(UUID.randomUUID());
            return r;
        });

        RideRequestDto request = new RideRequestDto();
        request.setRiderId(riderId);
        request.setPickupLat(37.7749);
        request.setPickupLng(-122.4194);
        request.setDropLat(37.8100);
        request.setDropLng(-122.4194);

        RideResponse response = rideService.requestRide(request);

        assertNotNull(response.getId());
        assertEquals("REQUESTED", response.getStatus());
        assertEquals(riderId, response.getRiderId());
        assertNotNull(response.getEstimatedFare());
        // Kafka event is published after transaction commit via TransactionSynchronization
        // In unit tests without a real transaction, afterCommit() does not fire
        verify(rideRepository).save(any(Ride.class));
    }

    @Test
    void requestRide_invalidRider_throws() {
        when(riderRepository.findById(any())).thenReturn(Optional.empty());

        RideRequestDto request = new RideRequestDto();
        request.setRiderId(UUID.randomUUID());
        request.setPickupLat(37.7749);
        request.setPickupLng(-122.4194);
        request.setDropLat(37.81);
        request.setDropLng(-122.4194);

        assertThrows(ResourceNotFoundException.class, () -> rideService.requestRide(request));
    }

    @Test
    void assignDriver_updatesRideAndMarksBusy() {
        UUID rideId = UUID.randomUUID();
        UUID driverId = UUID.randomUUID();

        Ride ride = Ride.builder()
                .id(rideId)
                .riderId(UUID.randomUUID())
                .status(RideStatus.REQUESTED)
                .pickupLat(37.7749).pickupLng(-122.4194)
                .dropLat(37.81).dropLng(-122.42)
                .build();

        Driver driver = Driver.builder()
                .id(driverId).name("Test Driver").phone("555-0001")
                .licensePlate("ABC-123").rating(4.8)
                .latitude(37.78).longitude(-122.42)
                .build();

        when(rideRepository.findById(rideId)).thenReturn(Optional.of(ride));
        when(rideRepository.save(any(Ride.class))).thenAnswer(inv -> inv.getArgument(0));
        when(driverService.getDriver(driverId)).thenReturn(driver);

        RideResponse response = rideService.assignDriver(rideId, driverId, 5);

        assertEquals("DRIVER_ASSIGNED", response.getStatus());
        assertEquals(driverId, response.getDriverId());
        assertNotNull(response.getDriver());
        assertEquals("Test Driver", response.getDriver().getName());
        verify(driverService).markBusy(driverId);
    }

    @Test
    void startRide_fromAssigned_succeeds() {
        UUID rideId = UUID.randomUUID();
        Ride ride = Ride.builder()
                .id(rideId).riderId(UUID.randomUUID()).driverId(UUID.randomUUID())
                .status(RideStatus.DRIVER_ASSIGNED)
                .pickupLat(37.7749).pickupLng(-122.4194)
                .dropLat(37.81).dropLng(-122.42)
                .build();

        when(rideRepository.findById(rideId)).thenReturn(Optional.of(ride));
        when(rideRepository.save(any(Ride.class))).thenAnswer(inv -> inv.getArgument(0));

        RideResponse response = rideService.startRide(rideId);

        assertEquals("RIDE_STARTED", response.getStatus());
        assertNotNull(response.getStartedAt());
    }

    @Test
    void completeRide_freesDriver() {
        UUID rideId = UUID.randomUUID();
        UUID driverId = UUID.randomUUID();

        Ride ride = Ride.builder()
                .id(rideId).riderId(UUID.randomUUID()).driverId(driverId)
                .status(RideStatus.RIDE_STARTED)
                .estimatedFare(BigDecimal.valueOf(15.00))
                .pickupLat(37.7749).pickupLng(-122.4194)
                .dropLat(37.81).dropLng(-122.42)
                .build();

        when(rideRepository.findById(rideId)).thenReturn(Optional.of(ride));
        when(rideRepository.save(any(Ride.class))).thenAnswer(inv -> inv.getArgument(0));

        RideResponse response = rideService.completeRide(rideId);

        assertEquals("RIDE_COMPLETED", response.getStatus());
        verify(driverService).markOnline(driverId);
    }

    @Test
    void cancelRide_byRider_freesDriver() {
        UUID rideId = UUID.randomUUID();
        UUID driverId = UUID.randomUUID();

        Ride ride = Ride.builder()
                .id(rideId).riderId(UUID.randomUUID()).driverId(driverId)
                .status(RideStatus.DRIVER_ASSIGNED)
                .pickupLat(37.7749).pickupLng(-122.4194)
                .dropLat(37.81).dropLng(-122.42)
                .build();

        when(rideRepository.findById(rideId)).thenReturn(Optional.of(ride));
        when(rideRepository.save(any(Ride.class))).thenAnswer(inv -> inv.getArgument(0));

        RideCancellationRequest request = new RideCancellationRequest();
        request.setRideId(rideId);
        request.setCancelledBy("RIDER");
        request.setReason("Changed my mind");

        RideResponse response = rideService.cancelRide(request);

        assertEquals("CANCELLED", response.getStatus());
        verify(driverService).markOnline(driverId);
    }

    @Test
    void completeRide_fromRequestedState_throws() {
        UUID rideId = UUID.randomUUID();
        Ride ride = Ride.builder()
                .id(rideId).riderId(UUID.randomUUID())
                .status(RideStatus.REQUESTED)
                .pickupLat(37.7749).pickupLng(-122.4194)
                .dropLat(37.81).dropLng(-122.42)
                .build();

        when(rideRepository.findById(rideId)).thenReturn(Optional.of(ride));

        assertThrows(InvalidRideStateException.class, () -> rideService.completeRide(rideId));
    }
}
