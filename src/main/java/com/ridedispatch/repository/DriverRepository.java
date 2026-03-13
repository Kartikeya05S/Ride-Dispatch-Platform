package com.ridedispatch.repository;

import com.ridedispatch.model.Driver;
import com.ridedispatch.model.Driver.DriverStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface DriverRepository extends JpaRepository<Driver, UUID> {

    List<Driver> findByStatus(DriverStatus status);

    @Query(value = """
        SELECT *, (
            6371 * acos(
                cos(radians(:lat)) * cos(radians(latitude)) *
                cos(radians(longitude) - radians(:lng)) +
                sin(radians(:lat)) * sin(radians(latitude))
            )
        ) AS distance
        FROM drivers
        WHERE status = 'ONLINE'
        AND latitude IS NOT NULL
        AND longitude IS NOT NULL
        HAVING distance <= :radiusKm
        ORDER BY distance ASC
        LIMIT :limit
        """, nativeQuery = true)
    List<Driver> findNearbyDrivers(
            @Param("lat") double lat,
            @Param("lng") double lng,
            @Param("radiusKm") double radiusKm,
            @Param("limit") int limit);

    @Query("SELECT COUNT(d) FROM Driver d WHERE d.status = :status")
    long countByStatus(@Param("status") DriverStatus status);
}
