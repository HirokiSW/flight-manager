package com.hiroki.flight_manager.booking;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "booking")
public class Booking {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "passenger_id", nullable = false)
    private UUID passengerId;

    @Column(name = "booking_reference", nullable = false, unique = true, length = 20)
    private String bookingReference;

    @Column(name = "booked_at", nullable = false)
    private Instant bookedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private BookingStatus status;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "refund_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal refundAmount;

    protected Booking() {
    }

    public Booking(
            UUID id,
            UUID passengerId,
            String bookingReference,
            Instant bookedAt,
            BookingStatus status,
            Instant cancelledAt,
            BigDecimal refundAmount
    ) {
        this.id = id;
        this.passengerId = passengerId;
        this.bookingReference = bookingReference;
        this.bookedAt = bookedAt;
        this.status = status;
        this.cancelledAt = cancelledAt;
        this.refundAmount = refundAmount;
    }

    public UUID getId() {
        return id;
    }

    public UUID getPassengerId() {
        return passengerId;
    }

    public String getBookingReference() {
        return bookingReference;
    }

    public Instant getBookedAt() {
        return bookedAt;
    }

    public BookingStatus getStatus() {
        return status;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public BigDecimal getRefundAmount() {
        return refundAmount;
    }

    public void cancel(Instant cancelledAt, BigDecimal refundAmount) {
        this.status = BookingStatus.CANCELLED;
        this.cancelledAt = cancelledAt;
        this.refundAmount = refundAmount;
    }
}
