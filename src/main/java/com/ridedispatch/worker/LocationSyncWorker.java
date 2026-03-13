package com.ridedispatch.worker;

import com.ridedispatch.model.Driver;
import com.ridedispatch.model.Driver.DriverStatus;
import com.ridedispatch.repository.DriverRepository;
import com.ridedispatch.service.GeohashIndexService;
import com.ridedispatch.service.LocationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Periodically syncs driver locations from the database to Redis GEO index + geohash zones.
 * Ensures Redis stays in sync even if real-time location updates were missed.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LocationSyncWorker {

    private final DriverRepository driverRepository;
    private final LocationService locationService;
    private final GeohashIndexService geohashIndexService;

    @Scheduled(fixedRate = 60000) // every 60 seconds
    public void syncOnlineDriverLocations() {
        List<Driver> onlineDrivers = driverRepository.findByStatus(DriverStatus.ONLINE);
        int synced = 0;

        for (Driver driver : onlineDrivers) {
            if (driver.getLatitude() != null && driver.getLongitude() != null) {
                locationService.updateLocation(driver.getId(), driver.getLatitude(), driver.getLongitude());
                geohashIndexService.updateDriverZone(driver.getId(), driver.getLatitude(), driver.getLongitude());
                synced++;
            }
        }

        log.debug("Location sync: {} online drivers synced to Redis GEO + geohash index", synced);
    }
}
