package com.hiroki.flight_manager.passenger;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PassengerRepository extends JpaRepository<Passenger, UUID> {

    Page<Passenger> findByUserId(UUID userId, Pageable pageable);
}
