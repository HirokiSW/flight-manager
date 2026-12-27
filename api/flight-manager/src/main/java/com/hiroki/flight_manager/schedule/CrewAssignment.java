package com.hiroki.flight_manager.schedule;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "crew_assignment")
public class CrewAssignment {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "flight_schedule_id", nullable = false)
    private UUID flightScheduleId;

    @Column(name = "crew_member_id", nullable = false)
    private UUID crewMemberId;

    @Enumerated(EnumType.STRING)
    @Column(name = "assigned_role", nullable = false, length = 30)
    private CrewRole assignedRole;

    protected CrewAssignment() {
    }

    public CrewAssignment(
            UUID id,
            UUID flightScheduleId,
            UUID crewMemberId,
            CrewRole assignedRole
    ) {
        this.id = id;
        this.flightScheduleId = flightScheduleId;
        this.crewMemberId = crewMemberId;
        this.assignedRole = assignedRole;
    }

    public UUID getId() {
        return id;
    }

    public UUID getFlightScheduleId() {
        return flightScheduleId;
    }

    public UUID getCrewMemberId() {
        return crewMemberId;
    }

    public CrewRole getAssignedRole() {
        return assignedRole;
    }
}
