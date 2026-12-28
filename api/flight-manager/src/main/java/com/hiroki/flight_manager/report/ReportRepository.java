package com.hiroki.flight_manager.report;

import com.hiroki.flight_manager.schedule.CrewRole;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ReportRepository {

    private final JdbcTemplate jdbc;

    public ReportRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * One row per booking that was booked or cancelled in the half-open range
     * [start, end). Segments and add-ons are pre-aggregated separately to avoid
     * a Cartesian fan-out when combining them.
     */
    public List<SalesBookingRow> findBookingTotalsInRange(Instant start, Instant end) {
        Timestamp from = Timestamp.from(start);
        Timestamp to = Timestamp.from(end);
        String sql = """
                WITH segment_totals AS (
                    SELECT booking_id, SUM(segment_cost) AS segment_total
                    FROM booking_segment
                    GROUP BY booking_id
                ),
                addon_totals AS (
                    SELECT booking_id, SUM(unit_price_at_booking * quantity) AS addon_total
                    FROM booking_additional_item
                    GROUP BY booking_id
                )
                SELECT b.booked_at,
                       b.cancelled_at,
                       b.refund_amount,
                       COALESCE(s.segment_total, 0) + COALESCE(a.addon_total, 0) AS booking_total
                FROM booking b
                LEFT JOIN segment_totals s ON s.booking_id = b.id
                LEFT JOIN addon_totals a ON a.booking_id = b.id
                WHERE (b.booked_at >= ? AND b.booked_at < ?)
                   OR (b.cancelled_at IS NOT NULL AND b.cancelled_at >= ? AND b.cancelled_at < ?)
                """;
        return jdbc.query(sql, (rs, rowNum) -> {
            Timestamp bookedAt = rs.getTimestamp("booked_at");
            Timestamp cancelledAt = rs.getTimestamp("cancelled_at");
            return new SalesBookingRow(
                    bookedAt.toInstant(),
                    cancelledAt == null ? null : cancelledAt.toInstant(),
                    rs.getBigDecimal("refund_amount"),
                    rs.getBigDecimal("booking_total"));
        }, from, to, from, to);
    }

    public List<CrewAssignmentRow> findCrewAssignmentsByDepartureRange(Instant start, Instant end) {
        Timestamp from = Timestamp.from(start);
        Timestamp to = Timestamp.from(end);
        String sql = """
                SELECT s.id AS schedule_id,
                       f.id AS flight_id,
                       f.flight_number,
                       f.origin_city_id,
                       f.destination_city_id,
                       s.departure_at,
                       s.arrival_at,
                       c.id AS crew_member_id,
                       c.first_name,
                       c.last_name,
                       ca.assigned_role
                FROM crew_assignment ca
                JOIN flight_schedule s ON s.id = ca.flight_schedule_id
                JOIN flight f ON f.id = s.flight_id
                JOIN crew_member c ON c.id = ca.crew_member_id
                WHERE s.departure_at >= ? AND s.departure_at < ?
                ORDER BY s.departure_at ASC, ca.crew_member_id ASC
                """;
        return jdbc.query(sql, (rs, rowNum) -> new CrewAssignmentRow(
                rs.getObject("schedule_id", UUID.class),
                rs.getObject("flight_id", UUID.class),
                rs.getString("flight_number"),
                rs.getObject("origin_city_id", UUID.class),
                rs.getObject("destination_city_id", UUID.class),
                rs.getTimestamp("departure_at").toInstant(),
                rs.getTimestamp("arrival_at").toInstant(),
                rs.getObject("crew_member_id", UUID.class),
                rs.getString("first_name"),
                rs.getString("last_name"),
                CrewRole.valueOf(rs.getString("assigned_role"))), from, to);
    }

    public record SalesBookingRow(
            Instant bookedAt,
            Instant cancelledAt,
            BigDecimal refundAmount,
            BigDecimal bookingTotal
    ) {
    }

    public record CrewAssignmentRow(
            UUID scheduleId,
            UUID flightId,
            String flightNumber,
            UUID originCityId,
            UUID destinationCityId,
            Instant departureAt,
            Instant arrivalAt,
            UUID crewMemberId,
            String firstName,
            String lastName,
            CrewRole role
    ) {
    }
}
