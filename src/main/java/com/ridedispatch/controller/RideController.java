package com.ridedispatch.controller;

import com.ridedispatch.dto.*;
import com.ridedispatch.service.RideService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/rides")
@RequiredArgsConstructor
public class RideController {

    private final RideService rideService;

    @PostMapping("/request")
    public ResponseEntity<ApiResponse<RideResponse>> requestRide(@Valid @RequestBody RideRequestDto request) {
        RideResponse ride = rideService.requestRide(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Ride requested, searching for drivers...", ride));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<RideResponse>> getRide(@PathVariable UUID id) {
        RideResponse ride = rideService.getRide(id);
        return ResponseEntity.ok(ApiResponse.ok(ride));
    }

    @PostMapping("/start")
    public ResponseEntity<ApiResponse<RideResponse>> startRide(@RequestParam UUID rideId) {
        RideResponse ride = rideService.startRide(rideId);
        return ResponseEntity.ok(ApiResponse.ok("Ride started", ride));
    }

    @PostMapping("/complete")
    public ResponseEntity<ApiResponse<RideResponse>> completeRide(@RequestParam UUID rideId) {
        RideResponse ride = rideService.completeRide(rideId);
        return ResponseEntity.ok(ApiResponse.ok("Ride completed", ride));
    }

    @PostMapping("/cancel")
    public ResponseEntity<ApiResponse<RideResponse>> cancelRide(@Valid @RequestBody RideCancellationRequest request) {
        RideResponse ride = rideService.cancelRide(request);
        return ResponseEntity.ok(ApiResponse.ok("Ride cancelled", ride));
    }

    @PostMapping("/rate-driver")
    public ResponseEntity<ApiResponse<Void>> rateDriver(@Valid @RequestBody RatingRequest request) {
        rideService.rateDriver(request);
        return ResponseEntity.ok(ApiResponse.ok("Rating submitted", null));
    }
}
