package com.hiroki.flight_manager.schedule;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "schedule_cabin_class")
public class ScheduleCabinClass {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "flight_schedule_id", nullable = false)
    private UUID flightScheduleId;

    @Column(name = "cabin_class_id", nullable = false)
    private UUID cabinClassId;

    @Column(name = "fare_price", nullable = false, precision = 10, scale = 2)
    private BigDecimal farePrice;

    @Column(name = "seat_capacity", nullable = false)
    private Integer seatCapacity;

    protected ScheduleCabinClass() {
    }

    public ScheduleCabinClass(
            UUID id,
            UUID flightScheduleId,
            UUID cabinClassId,
            BigDecimal farePrice,
            Integer seatCapacity
    ) {
        this.id = id;
        this.flightScheduleId = flightScheduleId;
        this.cabinClassId = cabinClassId;
        this.farePrice = farePrice;
        this.seatCapacity = seatCapacity;
    }

    public UUID getId() {
        return id;
    }

    public UUID getFlightScheduleId() {
        return flightScheduleId;
    }

    public UUID getCabinClassId() {
        return cabinClassId;
    }

    public BigDecimal getFarePrice() {
        return farePrice;
    }

    public Integer getSeatCapacity() {
        return seatCapacity;
    }
}
