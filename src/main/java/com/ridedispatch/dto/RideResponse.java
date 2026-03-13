package com.ridedispatch.dto;

import com.ridedispatch.model.Ride;
import lombok.Builder;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Data
@Builder
public class RideResponse {
    private UUID id;
    private UUID riderId;
    private UUID driverId;
    private Double pickupLat;
    private Double pickupLng;
    private Double dropLat;
    private Double dropLng;
    private String status;
    private String rideType;
    private BigDecimal estimatedFare;
    private BigDecimal actualFare;
    private BigDecimal surgeMultiplier;
    private Integer estimatedEtaMinutes;
    private Double distanceKm;
    private LocalDateTime createdAt;
    private LocalDateTime startedAt;
    private LocalDateTime completedAt;
    private DriverInfo driver;

    @Data
    @Builder
    public static class DriverInfo {
        private UUID id;
        private String name;
        private String phone;
        private String licensePlate;
        private Double rating;
        private Double latitude;
        private Double longitude;
    }

    public static RideResponse from(Ride ride) {
        return RideResponse.builder()
                .id(ride.getId())
                .riderId(ride.getRiderId())
                .driverId(ride.getDriverId())
                .pickupLat(ride.getPickupLat())
                .pickupLng(ride.getPickupLng())
                .dropLat(ride.getDropLat())
                .dropLng(ride.getDropLng())
                .status(ride.getStatus().name())
                .rideType(ride.getRideType().name())
                .estimatedFare(ride.getEstimatedFare())
                .actualFare(ride.getActualFare())
                .surgeMultiplier(ride.getSurgeMultiplier())
                .estimatedEtaMinutes(ride.getEstimatedEtaMinutes())
                .distanceKm(ride.getDistanceKm())
                .createdAt(ride.getCreatedAt())
                .startedAt(ride.getStartedAt())
                .completedAt(ride.getCompletedAt())
                .build();
    }
}
