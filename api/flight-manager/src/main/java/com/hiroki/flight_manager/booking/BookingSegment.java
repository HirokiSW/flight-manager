package com.hiroki.flight_manager.booking;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "booking_segment")
public class BookingSegment {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "booking_id", nullable = false)
    private UUID bookingId;

    @Column(name = "schedule_cabin_class_id", nullable = false)
    private UUID scheduleCabinClassId;

    @Column(name = "leg_order", nullable = false)
    private Integer legOrder;

    @Column(name = "segment_cost", nullable = false, precision = 10, scale = 2)
    private BigDecimal segmentCost;

    protected BookingSegment() {
    }

    public BookingSegment(
            UUID id,
            UUID bookingId,
            UUID scheduleCabinClassId,
            Integer legOrder,
            BigDecimal segmentCost
    ) {
        this.id = id;
        this.bookingId = bookingId;
        this.scheduleCabinClassId = scheduleCabinClassId;
        this.legOrder = legOrder;
        this.segmentCost = segmentCost;
    }

    public UUID getId() {
        return id;
    }

    public UUID getBookingId() {
        return bookingId;
    }

    public UUID getScheduleCabinClassId() {
        return scheduleCabinClassId;
    }

    public Integer getLegOrder() {
        return legOrder;
    }

    public BigDecimal getSegmentCost() {
        return segmentCost;
    }
}
