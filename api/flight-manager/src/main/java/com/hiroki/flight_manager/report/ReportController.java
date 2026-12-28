package com.hiroki.flight_manager.report;

import com.hiroki.flight_manager.report.dto.CrewAssignmentReportRow;
import com.hiroki.flight_manager.report.dto.SalesReportRow;
import com.hiroki.flight_manager.security.AccessRules;
import java.time.LocalDate;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/sales")
    @PreAuthorize(AccessRules.ADMIN)
    public List<SalesReportRow> salesReport(
            @RequestParam LocalDate from,
            @RequestParam LocalDate to,
            @RequestParam ReportPeriod period
    ) {
        return reportService.salesReport(from, to, period);
    }

    @GetMapping("/crew-assignments")
    @PreAuthorize(AccessRules.ADMIN)
    public List<CrewAssignmentReportRow> crewAssignmentsReport(
            @RequestParam LocalDate from,
            @RequestParam LocalDate to
    ) {
        return reportService.crewAssignmentsReport(from, to);
    }
}
