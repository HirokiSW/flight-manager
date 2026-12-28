package com.hiroki.flight_manager.report;

import com.hiroki.flight_manager.common.exception.BadRequestException;
import com.hiroki.flight_manager.report.dto.CrewAssignmentReportRow;
import com.hiroki.flight_manager.report.dto.SalesReportRow;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportService {

    private static final ZoneId MANILA = ZoneId.of("Asia/Manila");
    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final ReportRepository reportRepository;

    public ReportService(ReportRepository reportRepository) {
        this.reportRepository = reportRepository;
    }

    @Transactional(readOnly = true)
    public List<SalesReportRow> salesReport(LocalDate from, LocalDate to, ReportPeriod period) {
        validateRange(from, to);
        Instant start = from.atStartOfDay(MANILA).toInstant();
        Instant end = to.plusDays(1).atStartOfDay(MANILA).toInstant();

        Map<LocalDate, BucketTotals> buckets = new LinkedHashMap<>();
        for (LocalDate bucket = bucketStart(from, period);
                !bucket.isAfter(to);
                bucket = nextBucket(bucket, period)) {
            buckets.put(bucket, new BucketTotals());
        }

        for (ReportRepository.SalesBookingRow row
                : reportRepository.findBookingTotalsInRange(start, end)) {
            if (inRange(row.bookedAt(), start, end)) {
                LocalDate key = bucketStart(row.bookedAt().atZone(MANILA).toLocalDate(), period);
                BucketTotals bucket = buckets.get(key);
                bucket.gross = bucket.gross.add(money(row.bookingTotal()));
            }
            if (row.cancelledAt() != null && inRange(row.cancelledAt(), start, end)) {
                LocalDate key = bucketStart(row.cancelledAt().atZone(MANILA).toLocalDate(), period);
                BucketTotals bucket = buckets.get(key);
                BigDecimal refund = money(row.refundAmount());
                bucket.refunds = bucket.refunds.add(refund);
                bucket.cancellations++;
                bucket.fees = bucket.fees.add(money(row.bookingTotal()).subtract(refund));
            }
        }

        List<SalesReportRow> rows = new ArrayList<>();
        for (Map.Entry<LocalDate, BucketTotals> entry : buckets.entrySet()) {
            BucketTotals totals = entry.getValue();
            rows.add(new SalesReportRow(
                    entry.getKey().toString(),
                    totals.gross,
                    totals.refunds,
                    totals.cancellations,
                    totals.fees,
                    totals.gross.subtract(totals.refunds)));
        }
        return rows;
    }

    @Transactional(readOnly = true)
    public List<CrewAssignmentReportRow> crewAssignmentsReport(LocalDate from, LocalDate to) {
        validateRange(from, to);
        Instant start = from.atStartOfDay(MANILA).toInstant();
        Instant end = to.plusDays(1).atStartOfDay(MANILA).toInstant();
        return reportRepository.findCrewAssignmentsByDepartureRange(start, end).stream()
                .map(row -> new CrewAssignmentReportRow(
                        row.scheduleId(),
                        row.flightId(),
                        row.flightNumber(),
                        row.originCityId(),
                        row.destinationCityId(),
                        row.departureAt(),
                        row.arrivalAt(),
                        row.crewMemberId(),
                        row.firstName(),
                        row.lastName(),
                        row.role()))
                .toList();
    }

    private void validateRange(LocalDate from, LocalDate to) {
        if (from.isAfter(to)) {
            throw new BadRequestException("'from' must not be after 'to'");
        }
        if (to.isAfter(from.plusYears(5))) {
            throw new BadRequestException("Date range cannot exceed 5 years");
        }
    }

    private boolean inRange(Instant time, Instant start, Instant end) {
        return !time.isBefore(start) && time.isBefore(end);
    }

    private LocalDate bucketStart(LocalDate date, ReportPeriod period) {
        return switch (period) {
            case DAY -> date;
            case WEEK -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case MONTH -> date.withDayOfMonth(1);
            case YEAR -> date.withDayOfYear(1);
        };
    }

    private LocalDate nextBucket(LocalDate bucket, ReportPeriod period) {
        return switch (period) {
            case DAY -> bucket.plusDays(1);
            case WEEK -> bucket.plusWeeks(1);
            case MONTH -> bucket.plusMonths(1);
            case YEAR -> bucket.plusYears(1);
        };
    }

    private BigDecimal money(BigDecimal value) {
        if (value == null) {
            return ZERO;
        }
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private static final class BucketTotals {
        private BigDecimal gross = ZERO;
        private BigDecimal refunds = ZERO;
        private long cancellations = 0;
        private BigDecimal fees = ZERO;
    }
}
