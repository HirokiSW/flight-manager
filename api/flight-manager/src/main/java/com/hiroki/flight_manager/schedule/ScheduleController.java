package com.hiroki.flight_manager.schedule;

import com.hiroki.flight_manager.common.dto.PageResponse;
import com.hiroki.flight_manager.schedule.dto.AssignmentRequest;
import com.hiroki.flight_manager.schedule.dto.ScheduleRequest;
import com.hiroki.flight_manager.schedule.dto.ScheduleResponse;
import com.hiroki.flight_manager.schedule.dto.ScheduleSearchResponse;
import com.hiroki.flight_manager.security.AccessRules;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/schedules")
public class ScheduleController {

    private final ScheduleService scheduleService;
    private final ScheduleSearchService scheduleSearchService;

    public ScheduleController(
            ScheduleService scheduleService,
            ScheduleSearchService scheduleSearchService
    ) {
        this.scheduleService = scheduleService;
        this.scheduleSearchService = scheduleSearchService;
    }

    @GetMapping("/search")
    public PageResponse<ScheduleSearchResponse> searchSchedules(
            @RequestParam UUID originCityId,
            @RequestParam(required = false) UUID destinationCityId,
            @RequestParam(required = false) LocalDate date,
            @ParameterObject @PageableDefault(size = 20) Pageable pageable
    ) {
        return scheduleSearchService.searchSchedules(
                originCityId, destinationCityId, date, pageable);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(AccessRules.ADMIN)
    public ScheduleResponse createSchedule(@Valid @RequestBody ScheduleRequest request) {
        return scheduleService.createSchedule(request);
    }

    @GetMapping
    @PreAuthorize(AccessRules.ADMIN)
    public PageResponse<ScheduleResponse> listSchedules(
            @ParameterObject @PageableDefault(size = 20) Pageable pageable
    ) {
        return scheduleService.listSchedules(pageable);
    }

    @GetMapping("/{id}")
    @PreAuthorize(AccessRules.ADMIN)
    public ScheduleResponse getSchedule(@PathVariable UUID id) {
        return scheduleService.getSchedule(id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(AccessRules.ADMIN)
    public void deleteSchedule(@PathVariable UUID id) {
        scheduleService.deleteSchedule(id);
    }

    @PostMapping("/{id}/crew")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(AccessRules.ADMIN)
    public ScheduleResponse addAssignment(
            @PathVariable UUID id,
            @Valid @RequestBody AssignmentRequest request
    ) {
        return scheduleService.addAssignment(id, request);
    }

    @DeleteMapping("/{id}/crew/{crewMemberId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(AccessRules.ADMIN)
    public void removeAssignment(
            @PathVariable UUID id,
            @PathVariable UUID crewMemberId
    ) {
        scheduleService.removeAssignment(id, crewMemberId);
    }
}
