package com.revocart.reporting.service;

import com.revocart.reporting.entity.ReportSchedule;
import com.revocart.reporting.repository.ReportScheduleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Every minute, fires schedules whose next cron time has passed. The idempotency key
 * (schedule id + fire time) means two instances firing the same run create only one job.
 * Catch-up policy: at most one run is created per tick; lastRunAt moves to "now".
 */
@Component
@ConditionalOnProperty(prefix = "revocart.reporting.scheduler", name = "enabled", havingValue = "true", matchIfMissing = true)
public class ReportScheduleRunner {

    private static final Logger log = LoggerFactory.getLogger(ReportScheduleRunner.class);

    private final ReportScheduleRepository scheduleRepository;
    private final ReportExportService exportService;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final ZoneId zone;

    public ReportScheduleRunner(ReportScheduleRepository scheduleRepository, ReportExportService exportService,
                                PlatformTransactionManager txManager, Clock reportingClock, ZoneId reportZoneId) {
        this.scheduleRepository = scheduleRepository;
        this.exportService = exportService;
        this.tx = new TransactionTemplate(txManager);
        this.clock = reportingClock;
        this.zone = reportZoneId;
    }

    @Scheduled(fixedDelayString = "${revocart.reporting.scheduler.poll-interval-ms:60000}")
    public void runDueSchedules() {
        Instant now = clock.instant();
        for (ReportSchedule schedule : scheduleRepository.findByActiveTrue()) {
            try {
                fireIfDue(schedule, now);
            } catch (Exception ex) {
                log.error("Schedule {} could not be evaluated", schedule.getId(), ex);
            }
        }
    }

    void fireIfDue(ReportSchedule schedule, Instant now) {
        Instant base = schedule.getLastRunAt() != null ? schedule.getLastRunAt() : schedule.getCreatedAt();
        CronExpression cron = CronExpression.parse(schedule.getCronExpression());
        ZonedDateTime next = cron.next(base.atZone(zone));
        if (next == null || next.toInstant().isAfter(now)) {
            return;
        }
        int lookback = ((Number) schedule.getFilterParams().getOrDefault("lookbackDays", 7)).intValue();
        LocalDate to = now.atZone(zone).toLocalDate().minusDays(1);
        Map<String, Object> filters = new LinkedHashMap<>(schedule.getFilterParams());
        filters.remove("lookbackDays");
        filters.put("fromDate", to.minusDays(lookback - 1L).toString());
        filters.put("toDate", to.toString());

        exportService.requestScheduledExport(schedule,
                "schedule-" + schedule.getId() + "-" + next.toInstant().getEpochSecond(), filters);
        tx.executeWithoutResult(s -> scheduleRepository.findById(schedule.getId()).ifPresent(fresh -> {
            fresh.setLastRunAt(now);
            scheduleRepository.save(fresh);
        }));
        log.info("Schedule {} fired for {}", schedule.getId(), next);
    }
}
