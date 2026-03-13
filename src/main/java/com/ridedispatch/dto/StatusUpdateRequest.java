package com.ridedispatch.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import java.util.UUID;

@Data
public class StatusUpdateRequest {
    @NotNull(message = "Driver ID is required")
    private UUID driverId;

    @NotBlank(message = "Status is required")
    private String status;
}
