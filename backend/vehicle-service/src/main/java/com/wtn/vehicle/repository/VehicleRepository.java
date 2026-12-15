package com.wtn.vehicle.repository;

import com.wtn.vehicle.entity.Vehicle;
import com.wtn.vehicle.entity.VehicleStatus;
import java.math.BigDecimal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface VehicleRepository extends JpaRepository<Vehicle, Long> {
    @Query("""
        select v from Vehicle v
        where v.availabilityStatus = :status
          and (:type is null or lower(v.vehicleType) = lower(:type))
          and (:max is null or v.pricePerDay <= :max)
          and (locate(lower(:q), lower(v.vehicleName)) > 0
            or locate(lower(:q), lower(v.registrationNumber)) > 0)
        """)
    Page<Vehicle> search(String q, String type, BigDecimal max, VehicleStatus status, Pageable pageable);
}
