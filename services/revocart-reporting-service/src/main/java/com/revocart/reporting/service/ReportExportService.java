package com.revocart.reporting.service;

import com.revocart.reporting.config.CorrelationIdFilter;
import com.revocart.reporting.config.ReportingProperties;
import com.revocart.reporting.dto.ExportDtos.*;
import com.revocart.reporting.dto.PageResponse;
import com.revocart.reporting.entity.*;
import com.revocart.reporting.exception.ReportingException;
import com.revocart.reporting.repository.*;
import com.revocart.reporting.storage.ReportStorage;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Request/query side of exports and schedules. Generation itself lives in ReportJobWorker. */
@Service
public class ReportExportService {

    private final GeneratedReportJobRepository jobRepository;
    private final ReportDefinitionRepository definitionRepository;
    private final ReportScheduleRepository scheduleRepository;
    private final ReportAuditRepository audit;
    private final AnalyticsService analyticsService;
    private final ReportStorage storage;
    private final ReportingProperties properties;
    private final TransactionTemplate tx;

    public ReportExportService(GeneratedReportJobRepository jobRepository,
                               ReportDefinitionRepository definitionRepository,
                               ReportScheduleRepository scheduleRepository, ReportAuditRepository audit,
                               AnalyticsService analyticsService, ReportStorage storage,
                               ReportingProperties properties, PlatformTransactionManager txManager) {
        this.jobRepository = jobRepository;
        this.definitionRepository = definitionRepository;
        this.scheduleRepository = scheduleRepository;
        this.audit = audit;
        this.analyticsService = analyticsService;
        this.storage = storage;
        this.properties = properties;
        this.tx = new TransactionTemplate(txManager);
    }

    @Transactional(readOnly = true)
    public List<ReportCatalogItem> catalog(Set<String> permissions) {
        return definitionRepository.findByActiveTrueOrderByReportCodeAsc().stream()
                .filter(d -> permissions.contains(d.getRequiredPermission()))
                .map(d -> new ReportCatalogItem(d.getReportCode(), d.getTitle(), d.getRequiredPermission()))
                .toList();
    }

    /** Idempotent: same admin + same Idempotency-Key returns the original job. */
    public ExportJobResponse requestExport(UUID adminId, Set<String> permissions, String idempotencyKey,
                                           ExportRequest request) {
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 100) {
            throw ReportingException.badRequest("INVALID_IDEMPOTENCY_KEY",
                    "Idempotency-Key must be 1-100 characters.");
        }
        Optional<GeneratedReportJob> existing =
                jobRepository.findByRequestedByAdminIdAndIdempotencyKey(adminId, idempotencyKey);
        if (existing.isPresent()) {
            return toResponse(existing.get(), false);
        }
        ReportDefinition definition = definitionRepository.findByReportCode(request.reportCode())
                .filter(ReportDefinition::isActive)
                .orElseThrow(() -> ReportingException.notFound("REPORT_NOT_FOUND",
                        "Unknown report code " + request.reportCode() + "."));
        if (!permissions.contains(definition.getRequiredPermission())) {
            throw ReportingException.forbidden("FORBIDDEN", "Access denied.");
        }
        LocalDate[] range = analyticsService.resolveRange(request.fromDate(), request.toDate());
        Map<String, Object> filters = new LinkedHashMap<>();
        filters.put("fromDate", range[0].toString());
        filters.put("toDate", range[1].toString());
        if (request.currency() != null) {
            filters.put("currency", analyticsService.normalizeCurrency(request.currency()));
        }
        if (request.partnerId() != null) {
            filters.put("partnerId", request.partnerId().toString());
        }
        GeneratedReportJob job = newJob(definition.getId(), null, adminId, idempotencyKey, filters,
                request.format() == null ? ExportFormat.CSV : request.format());
        try {
            GeneratedReportJob saved = tx.execute(status -> {
                GeneratedReportJob s = jobRepository.saveAndFlush(job);
                audit.record(s.getId(), ReportAuditRepository.EXPORT_REQUESTED, adminId,
                        MDC.get(CorrelationIdFilter.CORRELATION_ID_MDC_KEY), definition.getReportCode());
                return s;
            });
            return toResponse(saved, false);
        } catch (DataIntegrityViolationException race) {
            // A concurrent request with the same key won; return its job.
            return toResponse(jobRepository.findByRequestedByAdminIdAndIdempotencyKey(adminId, idempotencyKey)
                    .orElseThrow(() -> race), false);
        }
    }

    /** Used by the schedule runner; the key makes a duplicate firing on two instances a no-op. */
    public void requestScheduledExport(ReportSchedule schedule, String idempotencyKey, Map<String, Object> filters) {
        GeneratedReportJob job = newJob(schedule.getDefinitionId(), schedule.getId(),
                schedule.getCreatedByAdminId(), idempotencyKey, filters, schedule.getExportFormat());
        try {
            tx.executeWithoutResult(status -> jobRepository.saveAndFlush(job));
        } catch (DataIntegrityViolationException duplicate) {
            // another instance already created this run
        }
    }

    private GeneratedReportJob newJob(UUID definitionId, UUID scheduleId, UUID adminId, String key,
                                      Map<String, Object> filters, ExportFormat format) {
        GeneratedReportJob job = new GeneratedReportJob();
        job.setDefinitionId(definitionId);
        job.setScheduleId(scheduleId);
        job.setRequestedByAdminId(adminId);
        job.setIdempotencyKey(key);
        job.setFilterParams(filters);
        job.setExportFormat(format);
        return job;
    }

    @Transactional
    public ExportJobResponse getJob(UUID jobId, UUID callerId, Set<String> permissions) {
        GeneratedReportJob job = jobRepository.findById(jobId).orElseThrow(() ->
                ReportingException.notFound("EXPORT_NOT_FOUND", "Export job not found."));
        if (!job.getRequestedByAdminId().equals(callerId) && !permissions.contains("REPORT_READ")) {
            // do not reveal that the job exists
            throw ReportingException.notFound("EXPORT_NOT_FOUND", "Export job not found.");
        }
        boolean link = job.getStatus() == ReportJobStatus.COMPLETED;
        if (link) {
            audit.record(jobId, ReportAuditRepository.DOWNLOAD_LINK_ISSUED, callerId,
                    MDC.get(CorrelationIdFilter.CORRELATION_ID_MDC_KEY), null);
        }
        return toResponse(job, link);
    }

    @Transactional(readOnly = true)
    public PageResponse<ExportJobResponse> listJobs(int page, int size) {
        var result = jobRepository.findAll(PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "requestedAt")));
        return PageResponse.from(result, j -> toResponse(j, false));
    }

    // ---- schedules --------------------------------------------------------------------------

    @Transactional
    public ScheduleResponse createSchedule(UUID adminId, Set<String> permissions, CreateScheduleRequest request) {
        ReportDefinition definition = definitionRepository.findByReportCode(request.reportCode())
                .filter(ReportDefinition::isActive)
                .orElseThrow(() -> ReportingException.notFound("REPORT_NOT_FOUND",
                        "Unknown report code " + request.reportCode() + "."));
        if (!permissions.contains(definition.getRequiredPermission())) {
            throw ReportingException.forbidden("FORBIDDEN", "Access denied.");
        }
        if (!CronExpression.isValidExpression(request.cronExpression())) {
            throw ReportingException.badRequest("INVALID_CRON",
                    "cronExpression must be a valid 6-field Spring cron expression.");
        }
        Map<String, Object> filters = new LinkedHashMap<>();
        filters.put("lookbackDays", request.lookbackDays() == null ? 7 : request.lookbackDays());
        if (request.currency() != null) {
            filters.put("currency", analyticsService.normalizeCurrency(request.currency()));
        }
        if (request.partnerId() != null) {
            filters.put("partnerId", request.partnerId().toString());
        }
        ReportSchedule schedule = new ReportSchedule();
        schedule.setDefinitionId(definition.getId());
        schedule.setCronExpression(request.cronExpression());
        schedule.setExportFormat(request.format() == null ? ExportFormat.CSV : request.format());
        schedule.setFilterParams(filters);
        schedule.setActive(true);
        schedule.setCreatedByAdminId(adminId);
        ReportSchedule saved = scheduleRepository.saveAndFlush(schedule);
        audit.record(null, ReportAuditRepository.SCHEDULE_CREATED, adminId,
                MDC.get(CorrelationIdFilter.CORRELATION_ID_MDC_KEY), saved.getId().toString());
        return toResponse(saved, definition.getReportCode());
    }

    @Transactional(readOnly = true)
    public List<ScheduleResponse> listSchedules() {
        return scheduleRepository.findAll().stream().map(s -> toResponse(s,
                definitionRepository.findById(s.getDefinitionId()).map(ReportDefinition::getReportCode).orElse("?"))).toList();
    }

    @Transactional
    public void deactivateSchedule(UUID scheduleId, UUID adminId) {
        ReportSchedule schedule = scheduleRepository.findById(scheduleId).orElseThrow(() ->
                ReportingException.notFound("SCHEDULE_NOT_FOUND", "Schedule not found."));
        schedule.setActive(false);
        scheduleRepository.save(schedule);
        audit.record(null, ReportAuditRepository.SCHEDULE_DEACTIVATED, adminId,
                MDC.get(CorrelationIdFilter.CORRELATION_ID_MDC_KEY), scheduleId.toString());
    }

    private ScheduleResponse toResponse(ReportSchedule s, String reportCode) {
        return new ScheduleResponse(s.getId(), reportCode, s.getCronExpression(), s.getExportFormat(),
                s.isActive(), s.getLastRunAt(), s.getCreatedAt());
    }

    private ExportJobResponse toResponse(GeneratedReportJob job, boolean withLink) {
        String code = definitionRepository.findById(job.getDefinitionId())
                .map(ReportDefinition::getReportCode).orElse(null);
        String url = withLink && job.getS3ObjectKey() != null
                ? storage.presignedGetUrl(job.getS3ObjectKey(), properties.getPresignedUrlTtl()) : null;
        return new ExportJobResponse(job.getId(), code, job.getStatus(), job.getExportFormat(),
                job.getRequestedAt(), job.getStartedAt(), job.getCompletedAt(), job.getExpiresAt(),
                job.getErrorMessage(), url);
    }
}
