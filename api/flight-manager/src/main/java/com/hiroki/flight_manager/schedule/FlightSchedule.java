package com.hiroki.flight_manager.schedule;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "flight_schedule")
public class FlightSchedule {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "flight_id", nullable = false)
    private UUID flightId;

    @Column(name = "departure_at", nullable = false)
    private Instant departureAt;

    @Column(name = "arrival_at", nullable = false)
    private Instant arrivalAt;

    protected FlightSchedule() {
    }

    public FlightSchedule(UUID id, UUID flightId, Instant departureAt, Instant arrivalAt) {
        this.id = id;
        this.flightId = flightId;
        this.departureAt = departureAt;
        this.arrivalAt = arrivalAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getFlightId() {
        return flightId;
    }

    public Instant getDepartureAt() {
        return departureAt;
    }

    public Instant getArrivalAt() {
        return arrivalAt;
    }
}
