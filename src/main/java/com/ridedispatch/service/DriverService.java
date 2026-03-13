package com.ridedispatch.service;

import com.ridedispatch.dto.DriverRegistrationRequest;
import com.ridedispatch.dto.LocationUpdateRequest;
import com.ridedispatch.dto.StatusUpdateRequest;
import com.ridedispatch.exception.ResourceNotFoundException;
import com.ridedispatch.model.Driver;
import com.ridedispatch.model.Driver.DriverStatus;
import com.ridedispatch.repository.DriverRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class DriverService {

    private final DriverRepository driverRepository;
    private final LocationService locationService;
    private final GeohashIndexService geohashIndexService;

    @Transactional
    public Driver register(DriverRegistrationRequest request) {
        Driver driver = Driver.builder()
                .name(request.getName())
                .email(request.getEmail())
                .phone(request.getPhone())
                .licensePlate(request.getLicensePlate())
                .vehicleType(request.getVehicleType() != null ?
                        Driver.VehicleType.valueOf(request.getVehicleType().toUpperCase()) :
                        Driver.VehicleType.STANDARD)
                .status(DriverStatus.OFFLINE)
                .build();

        driver = driverRepository.save(driver);
        log.info("Registered new driver: {} ({})", driver.getName(), driver.getId());
        return driver;
    }

    @Transactional
    public Driver updateLocation(LocationUpdateRequest request) {
        Driver driver = driverRepository.findById(request.getDriverId())
                .orElseThrow(() -> new ResourceNotFoundException("Driver", request.getDriverId()));

        driver.setLatitude(request.getLatitude());
        driver.setLongitude(request.getLongitude());
        driver = driverRepository.save(driver);

        // Update Redis GEO index + geohash zone if driver is online
        if (driver.getStatus() == DriverStatus.ONLINE) {
            locationService.updateLocation(driver.getId(), request.getLatitude(), request.getLongitude());
            geohashIndexService.updateDriverZone(driver.getId(), request.getLatitude(), request.getLongitude());
        }

        return driver;
    }

    @Transactional
    public Driver updateStatus(StatusUpdateRequest request) {
        Driver driver = driverRepository.findById(request.getDriverId())
                .orElseThrow(() -> new ResourceNotFoundException("Driver", request.getDriverId()));

        DriverStatus newStatus = DriverStatus.valueOf(request.getStatus().toUpperCase());
        DriverStatus oldStatus = driver.getStatus();
        driver.setStatus(newStatus);
        driver = driverRepository.save(driver);

        // Manage Redis location + geohash indexes
        if (newStatus == DriverStatus.ONLINE && driver.getLatitude() != null) {
            locationService.updateLocation(driver.getId(), driver.getLatitude(), driver.getLongitude());
            geohashIndexService.updateDriverZone(driver.getId(), driver.getLatitude(), driver.getLongitude());
        } else if (newStatus == DriverStatus.OFFLINE) {
            locationService.removeLocation(driver.getId());
            geohashIndexService.removeDriverFromZone(driver.getId());
        }

        log.info("Driver {} status changed: {} -> {}", driver.getId(), oldStatus, newStatus);
        return driver;
    }

    /**
     * Mark driver as busy (assigned to a ride).
     */
    @Transactional
    public void markBusy(UUID driverId) {
        Driver driver = driverRepository.findById(driverId)
                .orElseThrow(() -> new ResourceNotFoundException("Driver", driverId));

        driver.setStatus(DriverStatus.BUSY);
        driverRepository.save(driver);
        locationService.removeLocation(driverId);
        geohashIndexService.removeDriverFromZone(driverId);
        log.info("Driver {} marked as BUSY", driverId);
    }

    /**
     * Mark driver as online (available for rides).
     */
    @Transactional
    public void markOnline(UUID driverId) {
        Driver driver = driverRepository.findById(driverId)
                .orElseThrow(() -> new ResourceNotFoundException("Driver", driverId));

        driver.setStatus(DriverStatus.ONLINE);
        driverRepository.save(driver);
        if (driver.getLatitude() != null) {
            locationService.updateLocation(driverId, driver.getLatitude(), driver.getLongitude());
            geohashIndexService.updateDriverZone(driverId, driver.getLatitude(), driver.getLongitude());
        }
        log.info("Driver {} marked as ONLINE", driverId);
    }

    public Driver getDriver(UUID driverId) {
        return driverRepository.findById(driverId)
                .orElseThrow(() -> new ResourceNotFoundException("Driver", driverId));
    }
}
