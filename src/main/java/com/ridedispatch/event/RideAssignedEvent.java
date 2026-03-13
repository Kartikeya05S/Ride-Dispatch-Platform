package com.ridedispatch.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RideAssignedEvent {
    private UUID rideId;
    private UUID driverId;
    private UUID riderId;
    private Integer estimatedEtaMinutes;
}
