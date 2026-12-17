package com.revocart.reporting.repository;

import com.revocart.reporting.dto.AnalyticsDtos.*;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Read side: aggregate queries over the fact tables. Read-only; never touches other modules' data. */
@Repository
public class AnalyticsRepository {

    private final NamedParameterJdbcTemplate jdbc;
    private final ZoneId zone;

    public AnalyticsRepository(DataSource dataSource, ZoneId reportZoneId) {
        this.jdbc = new NamedParameterJdbcTemplate(dataSource);
        this.zone = reportZoneId;
    }

    private MapSqlParameterSource range(LocalDate from, LocalDate to) {
        OffsetDateTime start = from.atStartOfDay(zone).toOffsetDateTime();
        OffsetDateTime end = to.plusDays(1).atStartOfDay(zone).toOffsetDateTime();
        return new MapSqlParameterSource().addValue("from", from).addValue("to", to)
                .addValue("start", start).addValue("end", end);
    }

    private static BigDecimal bd(ResultSet rs, String col) throws SQLException {
        BigDecimal v = rs.getBigDecimal(col);
        return v == null ? BigDecimal.ZERO : v;
    }

    private static Instant instant(ResultSet rs, String col) throws SQLException {
        OffsetDateTime v = rs.getObject(col, OffsetDateTime.class);
        return v == null ? null : v.toInstant();
    }

    // ---- sales -----------------------------------------------------------------------------

    public SalesSummaryResponse sales(LocalDate from, LocalDate to, String currency) {
        MapSqlParameterSource params = range(from, to).addValue("currency", currency);
        return jdbc.queryForObject("""
                select coalesce(sum(orders_placed_count), 0) as placed,
                       coalesce(sum(gross_order_value), 0) as gross,
                       coalesce(sum(orders_cancelled_count), 0) as cancelled,
                       coalesce(sum(reconciled_captured_value), 0) as captured,
                       coalesce(sum(refunded_value), 0) as refunded
                  from fact_daily_sales
                 where report_date between :from and :to and currency = :currency
                """, params, (rs, i) -> {
            BigDecimal captured = bd(rs, "captured");
            BigDecimal refunded = bd(rs, "refunded");
            return new SalesSummaryResponse(from, to, currency,
                    new OperationalMetrics(rs.getLong("placed"), bd(rs, "gross"), rs.getLong("cancelled")),
                    new ReconciledFinancialMetrics(captured, refunded, captured.subtract(refunded)),
                    conditionBreakdown(params));
        });
    }

    private List<ConditionBreakdown> conditionBreakdown(MapSqlParameterSource params) {
        return jdbc.query("""
                select condition_type, sum(units_sold) as units, sum(gross_revenue) as revenue
                  from fact_product_performance
                 where report_date between :from and :to
                 group by condition_type order by condition_type
                """, params, (rs, i) -> new ConditionBreakdown(rs.getString("condition_type"),
                rs.getLong("units"), bd(rs, "revenue")));
    }

    public List<Map<String, Object>> salesDaily(LocalDate from, LocalDate to, int limit) {
        return jdbc.queryForList("""
                select report_date, currency, orders_placed_count, gross_order_value, orders_cancelled_count,
                       reconciled_captured_value, refunded_value
                  from fact_daily_sales where report_date between :from and :to
                 order by report_date, currency limit :limit
                """, range(from, to).addValue("limit", limit));
    }

    // ---- inventory -------------------------------------------------------------------------

    private static final String LATEST_STOCK = """
            select distinct on (product_id) product_id, available_quantity
              from fact_inventory_snapshots
             where snapshot_date <= :to and available_quantity is not null
             order by product_id, snapshot_date desc
            """;

    public InventorySummaryResponse inventory(LocalDate from, LocalDate to, int lowStockThreshold) {
        MapSqlParameterSource params = range(from, to).addValue("threshold", lowStockThreshold);
        long[] totals = jdbc.queryForObject("select count(*) as n, coalesce(sum(available_quantity), 0) as units, "
                + "count(*) filter (where available_quantity = 0) as oos from (" + LATEST_STOCK + ") s",
                params, (rs, i) -> new long[]{rs.getLong("n"), rs.getLong("units"), rs.getLong("oos")});
        long received = jdbc.queryForObject("""
                select coalesce(sum(received_quantity), 0) from fact_inventory_snapshots
                 where snapshot_date between :from and :to
                """, params, Long.class);
        List<LowStockItem> low = jdbc.query("select product_id, available_quantity from (" + LATEST_STOCK
                        + ") s where available_quantity <= :threshold order by available_quantity, product_id limit 20",
                params, (rs, i) -> new LowStockItem(rs.getObject("product_id", UUID.class),
                        rs.getInt("available_quantity")));
        RefurbishmentMetrics refurb = jdbc.queryForObject("""
                select coalesce(sum(intake_count), 0) as intake, coalesce(sum(quality_passed_count), 0) as passed,
                       coalesce(sum(quality_rejected_count), 0) as rejected
                  from fact_refurbishment_metrics where metric_date between :from and :to
                """, params, (rs, i) -> {
            long passed = rs.getLong("passed");
            long rejected = rs.getLong("rejected");
            Double rate = passed + rejected == 0 ? null : (double) passed / (passed + rejected);
            return new RefurbishmentMetrics(rs.getLong("intake"), passed, rejected, rate);
        });
        return new InventorySummaryResponse(from, to, totals[0], totals[1], totals[2], received,
                lowStockThreshold, low, refurb);
    }

    public List<Map<String, Object>> inventoryCurrent(LocalDate asOf, int limit) {
        return jdbc.queryForList("select product_id, available_quantity from (" + LATEST_STOCK
                        + ") s order by product_id limit :limit",
                new MapSqlParameterSource().addValue("to", asOf).addValue("limit", limit));
    }

    // ---- repairs ---------------------------------------------------------------------------

    public RepairSummaryResponse repairs(LocalDate from, LocalDate to) {
        MapSqlParameterSource params = range(from, to);
        Map<String, Long> statuses = new LinkedHashMap<>();
        jdbc.query("""
                select status, count(*) as n from fact_repair_operations
                 where booked_at >= :start and booked_at < :end group by status order by status
                """, params, rs -> {
            statuses.put(rs.getString("status"), rs.getLong("n"));
        });
        List<TechnicianLoad> workload = jdbc.query("""
                select technician_id, count(*) as assigned, count(completed_at) as completed
                  from fact_repair_operations
                 where booked_at >= :start and booked_at < :end and technician_id is not null
                 group by technician_id order by assigned desc, technician_id limit 20
                """, params, (rs, i) -> new TechnicianLoad(rs.getObject("technician_id", UUID.class),
                rs.getLong("assigned"), rs.getLong("completed")));
        return jdbc.queryForObject("""
                select count(*) as booked, count(completed_at) as completed, count(cancelled_at) as cancelled,
                       count(*) filter (where estimate_decision = 'APPROVED') as approved,
                       count(*) filter (where estimate_decision = 'REJECTED') as rejected,
                       avg(extract(epoch from (completed_at - booked_at)) / 3600.0)
                           filter (where completed_at is not null and booked_at is not null) as avg_hours
                  from fact_repair_operations where booked_at >= :start and booked_at < :end
                """, params, (rs, i) -> {
            long approved = rs.getLong("approved");
            long rejected = rs.getLong("rejected");
            Double rate = approved + rejected == 0 ? null : (double) approved / (approved + rejected);
            BigDecimal avg = rs.getBigDecimal("avg_hours");
            return new RepairSummaryResponse(from, to, rs.getLong("booked"), rs.getLong("completed"),
                    rs.getLong("cancelled"), approved, rejected, rate,
                    avg == null ? null : avg.doubleValue(), statuses, workload);
        });
    }

    public List<Map<String, Object>> repairJobs(LocalDate from, LocalDate to, int limit) {
        return jdbc.queryForList("""
                select repair_job_id, booked_at, status, technician_id, estimate_decision, completed_at, cancelled_at
                  from fact_repair_operations where booked_at >= :start and booked_at < :end
                 order by booked_at, repair_job_id limit :limit
                """, range(from, to).addValue("limit", limit));
    }

    // ---- support ---------------------------------------------------------------------------

    public SupportSummaryResponse support(LocalDate from, LocalDate to) {
        MapSqlParameterSource params = range(from, to).addValue("now", OffsetDateTime.now());
        Map<String, Long> byPriority = new LinkedHashMap<>();
        jdbc.query("""
                select coalesce(priority, 'UNSPECIFIED') as p, count(*) as n from fact_support_sla_metrics
                 where created_at >= :start and created_at < :end group by 1 order by 1
                """, params, rs -> {
            byPriority.put(rs.getString("p"), rs.getLong("n"));
        });
        return jdbc.queryForObject("""
                select count(*) as created,
                       count(resolved_at) as resolved,
                       count(*) filter (where escalated) as escalated,
                       count(*) filter (where status <> 'RESOLVED') as open_now,
                       count(*) filter (where sla_due_at is not null and
                             ((resolved_at is not null and resolved_at > sla_due_at) or
                              (resolved_at is null and :now > sla_due_at))) as breached,
                       count(*) filter (where sla_due_at is not null) as with_sla,
                       avg(extract(epoch from (resolved_at - created_at)) / 3600.0)
                           filter (where resolved_at is not null) as avg_hours
                  from fact_support_sla_metrics where created_at >= :start and created_at < :end
                """, params, (rs, i) -> {
            long breached = rs.getLong("breached");
            long withSla = rs.getLong("with_sla");
            Double compliance = withSla == 0 ? null : (double) (withSla - breached) / withSla;
            BigDecimal avg = rs.getBigDecimal("avg_hours");
            return new SupportSummaryResponse(from, to, rs.getLong("created"), rs.getLong("resolved"),
                    rs.getLong("escalated"), rs.getLong("open_now"), breached, compliance,
                    avg == null ? null : avg.doubleValue(), byPriority);
        });
    }

    public List<Map<String, Object>> supportTickets(LocalDate from, LocalDate to, int limit) {
        return jdbc.queryForList("""
                select ticket_id, category, priority, status, created_at, sla_due_at, escalated, resolved_at
                  from fact_support_sla_metrics where created_at >= :start and created_at < :end
                 order by created_at, ticket_id limit :limit
                """, range(from, to).addValue("limit", limit));
    }

    // ---- partner settlement ----------------------------------------------------------------

    private static PartnerSettlementSummaryResponse mapPartner(ResultSet rs, int i) throws SQLException {
        BigDecimal payable = bd(rs, "payable_value");
        BigDecimal paid = bd(rs, "paid_value");
        return new PartnerSettlementSummaryResponse(rs.getObject("partner_id", UUID.class), rs.getString("currency"),
                rs.getLong("purchase_orders_count"), rs.getLong("ordered_units"), rs.getLong("goods_received_count"),
                rs.getLong("received_units"), payable, paid, payable.subtract(paid),
                instant(rs, "approved_at"), instant(rs, "last_payout_at"));
    }

    public Optional<PartnerSettlementSummaryResponse> partnerSettlement(UUID partnerId) {
        return jdbc.query("select * from fact_procurement_partner_summary where partner_id = :id",
                new MapSqlParameterSource("id", partnerId), AnalyticsRepository::mapPartner).stream().findFirst();
    }

    public List<PartnerSettlementSummaryResponse> allPartnerSettlements(int limit) {
        return jdbc.query("select * from fact_procurement_partner_summary order by partner_id limit :limit",
                new MapSqlParameterSource("limit", limit), AnalyticsRepository::mapPartner);
    }
}
