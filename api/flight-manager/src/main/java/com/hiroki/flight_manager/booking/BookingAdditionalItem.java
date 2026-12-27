package com.hiroki.flight_manager.booking;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "booking_additional_item")
public class BookingAdditionalItem {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "booking_id", nullable = false)
    private UUID bookingId;

    @Column(name = "additional_item_id", nullable = false)
    private UUID additionalItemId;

    @Column(name = "quantity", nullable = false)
    private Integer quantity;

    @Column(name = "unit_price_at_booking", nullable = false, precision = 10, scale = 2)
    private BigDecimal unitPriceAtBooking;

    protected BookingAdditionalItem() {
    }

    public BookingAdditionalItem(
            UUID id,
            UUID bookingId,
            UUID additionalItemId,
            Integer quantity,
            BigDecimal unitPriceAtBooking
    ) {
        this.id = id;
        this.bookingId = bookingId;
        this.additionalItemId = additionalItemId;
        this.quantity = quantity;
        this.unitPriceAtBooking = unitPriceAtBooking;
    }

    public UUID getId() {
        return id;
    }

    public UUID getBookingId() {
        return bookingId;
    }

    public UUID getAdditionalItemId() {
        return additionalItemId;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public BigDecimal getUnitPriceAtBooking() {
        return unitPriceAtBooking;
    }
}
