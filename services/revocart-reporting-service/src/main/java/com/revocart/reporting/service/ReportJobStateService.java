package com.revocart.reporting.service;

import com.revocart.reporting.config.ReportingProperties;
import com.revocart.reporting.entity.GeneratedReportJob;
import com.revocart.reporting.event.EventTypes;
import com.revocart.reporting.event.producer.OutboxService;
import com.revocart.reporting.repository.GeneratedReportJobRepository;
import com.revocart.reporting.repository.ReportAuditRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Each method is one short transaction. The repository's @Modifying queries need a surrounding
 * transaction, which is why they are only ever called from here.
 */
@Service
public class ReportJobStateService {

    private final GeneratedReportJobRepository jobRepository;
    private final OutboxService outboxService;
    private final ReportAuditRepository audit;
    private final ReportingProperties properties;
    private final Clock clock;

    public ReportJobStateService(GeneratedReportJobRepository jobRepository, OutboxService outboxService,
                                 ReportAuditRepository audit, ReportingProperties properties, Clock reportingClock) {
        this.jobRepository = jobRepository;
        this.outboxService = outboxService;
        this.audit = audit;
        this.properties = properties;
        this.clock = reportingClock;
    }

    /** @return true if this caller won the REQUESTED -> GENERATING race. */
    @Transactional
    public boolean claim(UUID jobId) {
        return jobRepository.claim(jobId, clock.instant()) == 1;
    }

    @Transactional
    public void complete(UUID jobId, String reportCode, String objectKey) {
        GeneratedReportJob job = jobRepository.findById(jobId).orElseThrow();
        Instant now = clock.instant();
        job.markCompleted(objectKey, now, now.plus(properties.getExportRetention()));
        jobRepository.save(job);
        audit.record(jobId, ReportAuditRepository.EXPORT_COMPLETED, job.getRequestedByAdminId(), null, reportCode);
        if (job.getScheduleId() != null) {
            Map<String, Object> payload = new HashMap<>();
            payload.put("jobId", jobId.toString());
            payload.put("scheduleId", job.getScheduleId().toString());
            payload.put("reportCode", reportCode);
            payload.put("completedAt", now.toString());
            outboxService.enqueue(EventTypes.TOPIC_EXPORT, EventTypes.SCHEDULED_REPORT_GENERATED,
                    jobId.toString(), payload);
        }
    }

    @Transactional
    public void fail(UUID jobId, String message) {
        GeneratedReportJob job = jobRepository.findById(jobId).orElseThrow();
        job.markFailed(message, clock.instant());
        jobRepository.save(job);
        audit.record(jobId, ReportAuditRepository.EXPORT_FAILED, job.getRequestedByAdminId(), null, message);
    }

    @Transactional
    public void expire(UUID jobId) {
        jobRepository.findById(jobId).ifPresent(job -> {
            job.markExpired();
            jobRepository.save(job);
            audit.record(jobId, ReportAuditRepository.EXPORT_EXPIRED, null, null, null);
        });
    }
}
