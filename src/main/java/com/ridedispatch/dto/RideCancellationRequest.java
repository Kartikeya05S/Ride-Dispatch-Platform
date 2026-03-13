package com.ridedispatch.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import java.util.UUID;

@Data
public class RideCancellationRequest {
    @NotNull(message = "Ride ID is required")
    private UUID rideId;

    @NotBlank(message = "Cancelled by is required (RIDER or DRIVER)")
    private String cancelledBy;

    private String reason;
}
