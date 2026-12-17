package com.revocart.reporting.repository;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.util.UUID;

/** Append-only audit trail for report exports (report_audit_log). */
@Repository
public class ReportAuditRepository {

    public static final String EXPORT_REQUESTED = "EXPORT_REQUESTED";
    public static final String EXPORT_COMPLETED = "EXPORT_COMPLETED";
    public static final String EXPORT_FAILED = "EXPORT_FAILED";
    public static final String EXPORT_EXPIRED = "EXPORT_EXPIRED";
    public static final String DOWNLOAD_LINK_ISSUED = "DOWNLOAD_LINK_ISSUED";
    public static final String SCHEDULE_CREATED = "SCHEDULE_CREATED";
    public static final String SCHEDULE_DEACTIVATED = "SCHEDULE_DEACTIVATED";

    private final NamedParameterJdbcTemplate jdbc;

    public ReportAuditRepository(DataSource dataSource) {
        this.jdbc = new NamedParameterJdbcTemplate(dataSource);
    }

    public void record(UUID jobId, String action, UUID actorId, String correlationId, String detail) {
        String safeDetail = detail != null && detail.length() > 500 ? detail.substring(0, 500) : detail;
        jdbc.update("""
                insert into report_audit_log (id, job_id, action, actor_id, correlation_id, detail)
                values (:id, :job, :action, :actor, :corr, :detail)
                """, new MapSqlParameterSource().addValue("id", UUID.randomUUID()).addValue("job", jobId)
                .addValue("action", action).addValue("actor", actorId)
                .addValue("corr", correlationId).addValue("detail", safeDetail));
    }
}
