package com.ridedispatch.controller;

import com.ridedispatch.dto.*;
import com.ridedispatch.model.Driver;
import com.ridedispatch.service.DriverService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/drivers")
@RequiredArgsConstructor
public class DriverController {

    private final DriverService driverService;

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<Driver>> register(@Valid @RequestBody DriverRegistrationRequest request) {
        Driver driver = driverService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Driver registered successfully", driver));
    }

    @PostMapping("/location")
    public ResponseEntity<ApiResponse<Driver>> updateLocation(@Valid @RequestBody LocationUpdateRequest request) {
        Driver driver = driverService.updateLocation(request);
        return ResponseEntity.ok(ApiResponse.ok("Location updated", driver));
    }

    @PostMapping("/status")
    public ResponseEntity<ApiResponse<Driver>> updateStatus(@Valid @RequestBody StatusUpdateRequest request) {
        Driver driver = driverService.updateStatus(request);
        return ResponseEntity.ok(ApiResponse.ok("Status updated to " + driver.getStatus(), driver));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<Driver>> getDriver(@PathVariable UUID id) {
        Driver driver = driverService.getDriver(id);
        return ResponseEntity.ok(ApiResponse.ok(driver));
    }
}
