package com.hiroki.flight_manager.report.dto;

import java.math.BigDecimal;

public record SalesReportRow(
        String bucket,
        BigDecimal gross,
        BigDecimal refunds,
        long cancellations,
        BigDecimal fees,
        BigDecimal net
) {
}
