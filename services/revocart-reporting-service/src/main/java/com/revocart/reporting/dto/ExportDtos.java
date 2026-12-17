package com.revocart.reporting.dto;

import com.revocart.reporting.entity.ExportFormat;
import com.revocart.reporting.entity.ReportJobStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class ExportDtos {

    private ExportDtos() {
    }

    public record ExportRequest(@NotBlank @Size(max = 100) String reportCode, ExportFormat format,
                                LocalDate fromDate, LocalDate toDate,
                                @Size(min = 3, max = 3) String currency, UUID partnerId) {
    }

    public record ExportJobResponse(UUID jobId, String reportCode, ReportJobStatus status, ExportFormat format,
                                    Instant requestedAt, Instant startedAt, Instant completedAt,
                                    Instant expiresAt, String errorMessage, String downloadUrl) {
    }

    public record ReportCatalogItem(String reportCode, String title, String requiredPermission) {
    }

    public record CreateScheduleRequest(@NotBlank @Size(max = 100) String reportCode,
                                        @NotBlank @Size(max = 100) String cronExpression,
                                        ExportFormat format, @Min(1) @Max(366) Integer lookbackDays,
                                        @Size(min = 3, max = 3) String currency, UUID partnerId) {
    }

    public record ScheduleResponse(UUID scheduleId, String reportCode, String cronExpression, ExportFormat format,
                                   boolean active, Instant lastRunAt, Instant createdAt) {
    }
}
