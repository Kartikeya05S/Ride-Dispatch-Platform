package com.ridedispatch.repository;

import com.ridedispatch.model.Ride;
import com.ridedispatch.model.Ride.RideStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Repository
public interface RideRepository extends JpaRepository<Ride, UUID> {

    List<Ride> findByRiderIdAndStatus(UUID riderId, RideStatus status);

    List<Ride> findByDriverIdAndStatus(UUID driverId, RideStatus status);

    List<Ride> findByStatus(RideStatus status);

    @Query("SELECT COUNT(r) FROM Ride r WHERE r.status = :status AND r.createdAt >= :since")
    long countByStatusSince(@Param("status") RideStatus status, @Param("since") LocalDateTime since);

    @Query("SELECT COUNT(r) FROM Ride r WHERE r.createdAt >= :since")
    long countRidesSince(@Param("since") LocalDateTime since);
}
