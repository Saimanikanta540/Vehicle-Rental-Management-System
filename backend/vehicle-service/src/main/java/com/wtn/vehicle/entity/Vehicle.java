package com.wtn.vehicle.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "vehicles")
public class Vehicle {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long vehicleId;
    private String vehicleName;
    private String vehicleType;
    private String registrationNumber;
    @Column(precision = 10, scale = 2)
    private BigDecimal pricePerDay;
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 3)
    private String currency = "INR";
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private VehicleStatus availabilityStatus;
    @Version
    private long version;
    private LocalDateTime retiredAt;

    public void edit(String name, String type, String registration, BigDecimal price, VehicleStatus status) {
        vehicleName = name;
        vehicleType = type;
        registrationNumber = registration;
        pricePerDay = price.setScale(2);
        changeStatus(status);
    }

    public void changeStatus(VehicleStatus status) {
        if (availabilityStatus == VehicleStatus.RETIRED || status == VehicleStatus.RETIRED) {
            throw new IllegalStateException("Retirement is final and requires DELETE");
        }
        availabilityStatus = status;
    }

    public void retire() {
        availabilityStatus = VehicleStatus.RETIRED;
        retiredAt = LocalDateTime.now(ZoneOffset.UTC);
    }

    public Long getVehicleId() { return vehicleId; }
    public String getVehicleName() { return vehicleName; }
    public String getVehicleType() { return vehicleType; }
    public String getRegistrationNumber() { return registrationNumber; }
    public BigDecimal getPricePerDay() { return pricePerDay; }
    public String getCurrency() { return currency; }
    public VehicleStatus getAvailabilityStatus() { return availabilityStatus; }
    public long getVersion() { return version; }
}
