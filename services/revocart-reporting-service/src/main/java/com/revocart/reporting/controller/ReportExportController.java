package com.revocart.reporting.controller;

import com.revocart.reporting.dto.ExportDtos.*;
import com.revocart.reporting.dto.PageResponse;
import com.revocart.reporting.service.ReportExportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/admin/reports")
@Validated
@Tag(name = "Report exports", description = "Async CSV exports and schedules (Module 10)")
public class ReportExportController {

    private final ReportExportService exportService;

    public ReportExportController(ReportExportService exportService) {
        this.exportService = exportService;
    }

    private static UUID adminId(Authentication auth) {
        return UUID.fromString(((Jwt) auth.getPrincipal()).getSubject());
    }

    private static Set<String> authorities(Authentication auth) {
        return auth.getAuthorities().stream().map(GrantedAuthority::getAuthority).collect(Collectors.toSet());
    }

    @GetMapping
    @PreAuthorize("hasAuthority('REPORT_READ')")
    @Operation(summary = "Reports the caller is allowed to export")
    public List<ReportCatalogItem> catalog(Authentication auth) {
        return exportService.catalog(authorities(auth));
    }

    @PostMapping("/exports")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PreAuthorize("hasAuthority('REPORT_EXPORT')")
    @Operation(summary = "Request an export; returns 202 and a job to poll. Idempotency-Key required")
    public ExportJobResponse requestExport(Authentication auth,
                                           @RequestHeader("Idempotency-Key") String idempotencyKey,
                                           @Valid @RequestBody ExportRequest request) {
        return exportService.requestExport(adminId(auth), authorities(auth), idempotencyKey, request);
    }

    @GetMapping("/exports/{jobId}")
    @PreAuthorize("hasAuthority('REPORT_EXPORT') or hasAuthority('REPORT_READ')")
    @Operation(summary = "Job status; when COMPLETED includes a short-lived download URL")
    public ExportJobResponse getExport(Authentication auth, @PathVariable UUID jobId) {
        return exportService.getJob(jobId, adminId(auth), authorities(auth));
    }

    @GetMapping("/exports")
    @PreAuthorize("hasAuthority('REPORT_READ')")
    @Operation(summary = "All export jobs, newest first")
    public PageResponse<ExportJobResponse> listExports(@RequestParam(defaultValue = "0") @Min(0) int page,
                                                       @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return exportService.listJobs(page, size);
    }

    @PostMapping("/schedules")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('REPORT_EXPORT')")
    @Operation(summary = "Create a recurring export (Spring 6-field cron)")
    public ScheduleResponse createSchedule(Authentication auth, @Valid @RequestBody CreateScheduleRequest request) {
        return exportService.createSchedule(adminId(auth), authorities(auth), request);
    }

    @GetMapping("/schedules")
    @PreAuthorize("hasAuthority('REPORT_READ')")
    public List<ScheduleResponse> listSchedules() {
        return exportService.listSchedules();
    }

    @DeleteMapping("/schedules/{scheduleId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('REPORT_EXPORT')")
    @Operation(summary = "Deactivate a schedule")
    public void deactivateSchedule(Authentication auth, @PathVariable UUID scheduleId) {
        exportService.deactivateSchedule(scheduleId, adminId(auth));
    }
}
