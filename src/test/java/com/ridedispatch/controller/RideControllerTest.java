package com.ridedispatch.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ridedispatch.dto.RideRequestDto;
import com.ridedispatch.dto.RideResponse;
import com.ridedispatch.config.RateLimitConfig;
import com.ridedispatch.interceptor.RateLimitInterceptor;
import com.ridedispatch.exception.ResourceNotFoundException;
import com.ridedispatch.service.RideService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(RideController.class)
@Import({RateLimitConfig.class, RateLimitInterceptor.class})
class RideControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @MockBean private RideService rideService;

    @Test
    void requestRide_validRequest_returns201() throws Exception {
        UUID rideId = UUID.randomUUID();
        UUID riderId = UUID.randomUUID();

        RideResponse response = RideResponse.builder()
                .id(rideId)
                .riderId(riderId)
                .status("REQUESTED")
                .pickupLat(37.7749)
                .pickupLng(-122.4194)
                .dropLat(37.81)
                .dropLng(-122.42)
                .estimatedFare(BigDecimal.valueOf(12.50))
                .surgeMultiplier(BigDecimal.ONE)
                .createdAt(LocalDateTime.now())
                .build();

        when(rideService.requestRide(any(RideRequestDto.class))).thenReturn(response);

        RideRequestDto request = new RideRequestDto();
        request.setRiderId(riderId);
        request.setPickupLat(37.7749);
        request.setPickupLng(-122.4194);
        request.setDropLat(37.81);
        request.setDropLng(-122.42);

        mockMvc.perform(post("/rides/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(rideId.toString()))
                .andExpect(jsonPath("$.data.status").value("REQUESTED"));
    }

    @Test
    void requestRide_missingRiderId_returns400() throws Exception {
        RideRequestDto request = new RideRequestDto();
        request.setPickupLat(37.7749);
        request.setPickupLng(-122.4194);
        request.setDropLat(37.81);
        request.setDropLng(-122.42);

        mockMvc.perform(post("/rides/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void getRide_existingRide_returns200() throws Exception {
        UUID rideId = UUID.randomUUID();

        RideResponse response = RideResponse.builder()
                .id(rideId)
                .riderId(UUID.randomUUID())
                .status("DRIVER_ASSIGNED")
                .estimatedFare(BigDecimal.valueOf(15.00))
                .build();

        when(rideService.getRide(rideId)).thenReturn(response);

        mockMvc.perform(get("/rides/" + rideId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("DRIVER_ASSIGNED"));
    }

    @Test
    void getRide_notFound_returns404() throws Exception {
        UUID rideId = UUID.randomUUID();
        when(rideService.getRide(rideId)).thenThrow(new ResourceNotFoundException("Ride", rideId));

        mockMvc.perform(get("/rides/" + rideId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void startRide_returns200() throws Exception {
        UUID rideId = UUID.randomUUID();
        RideResponse response = RideResponse.builder()
                .id(rideId).status("RIDE_STARTED").build();

        when(rideService.startRide(rideId)).thenReturn(response);

        mockMvc.perform(post("/rides/start").param("rideId", rideId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RIDE_STARTED"));
    }

    @Test
    void completeRide_returns200() throws Exception {
        UUID rideId = UUID.randomUUID();
        RideResponse response = RideResponse.builder()
                .id(rideId).status("RIDE_COMPLETED")
                .actualFare(BigDecimal.valueOf(15.00)).build();

        when(rideService.completeRide(rideId)).thenReturn(response);

        mockMvc.perform(post("/rides/complete").param("rideId", rideId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RIDE_COMPLETED"));
    }
}
