package com.revocart.reporting.service;

import com.revocart.reporting.storage.ReportStorage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Deletes the stored file of every COMPLETED job past expires_at, then marks it EXPIRED. */
@Component
@ConditionalOnProperty(prefix = "revocart.reporting.retention", name = "enabled", havingValue = "true", matchIfMissing = true)
public class ReportRetentionJob {

    private static final Logger log = LoggerFactory.getLogger(ReportRetentionJob.class);

    private final NamedParameterJdbcTemplate jdbc;
    private final ReportStorage storage;
    private final ReportJobStateService stateService;
    private final Clock clock;

    public ReportRetentionJob(DataSource dataSource, ReportStorage storage, ReportJobStateService stateService,
                              Clock reportingClock) {
        this.jdbc = new NamedParameterJdbcTemplate(dataSource);
        this.storage = storage;
        this.stateService = stateService;
        this.clock = reportingClock;
    }

    @Scheduled(fixedDelayString = "${revocart.reporting.retention.poll-interval-ms:3600000}")
    public void sweep() {
        List<Map<String, Object>> due = jdbc.queryForList("""
                select id, s3_object_key from generated_report_jobs
                 where status = 'COMPLETED' and expires_at < :now order by expires_at limit 100
                """, new MapSqlParameterSource("now", clock.instant().atOffset(ZoneOffset.UTC)));
        for (Map<String, Object> row : due) {
            UUID id = (UUID) row.get("id");
            try {
                String key = (String) row.get("s3_object_key");
                if (key != null) {
                    storage.delete(key);
                }
                stateService.expire(id);
            } catch (Exception ex) {
                // keep COMPLETED so the next sweep retries the delete
                log.warn("Retention could not expire report job {}: {}", id, ex.getMessage());
            }
        }
    }
}
