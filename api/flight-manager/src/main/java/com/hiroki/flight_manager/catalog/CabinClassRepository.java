package com.hiroki.flight_manager.catalog;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CabinClassRepository extends JpaRepository<CabinClass, UUID> {
}
