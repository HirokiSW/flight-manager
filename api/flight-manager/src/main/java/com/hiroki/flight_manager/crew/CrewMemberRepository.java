package com.hiroki.flight_manager.crew;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CrewMemberRepository extends JpaRepository<CrewMember, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CrewMember c where c.id = :id")
    Optional<CrewMember> findByIdForUpdate(@Param("id") UUID id);
}
