package com.hiroki.flight_manager.flight;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FlightRepository extends JpaRepository<Flight, UUID> {
}
