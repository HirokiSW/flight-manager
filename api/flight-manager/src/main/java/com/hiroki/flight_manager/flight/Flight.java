package com.hiroki.flight_manager.flight;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "flight")
public class Flight {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "flight_number", nullable = false, unique = true, length = 20)
    private String flightNumber;

    @Column(name = "origin_city_id", nullable = false)
    private UUID originCityId;

    @Column(name = "destination_city_id", nullable = false)
    private UUID destinationCityId;

    protected Flight() {
    }

    public UUID getId() {
        return id;
    }

    public String getFlightNumber() {
        return flightNumber;
    }

    public UUID getOriginCityId() {
        return originCityId;
    }

    public UUID getDestinationCityId() {
        return destinationCityId;
    }
}
