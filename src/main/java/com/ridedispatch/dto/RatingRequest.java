package com.ridedispatch.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import java.util.UUID;

@Data
public class RatingRequest {
    @NotNull
    private UUID rideId;

    @NotNull
    @Min(1) @Max(5)
    private Integer rating;
}
