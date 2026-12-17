package com.revocart.reporting.repository;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * Write side of the CQRS read models. All methods are "apply this delta / this state"
 * upserts and must run inside the caller's transaction (the projection service is
 * {@code @Transactional}); de-duplication through processed_events guarantees each delta is
 * applied once.
 */
@Repository
public class ProjectionRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public ProjectionRepository(DataSource dataSource) {
        this.jdbc = new NamedParameterJdbcTemplate(dataSource);
    }

    private static OffsetDateTime ts(Instant instant) {
        return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
    }

    /** @return true when this event id was not seen before by this consumer group. */
    public boolean markProcessed(UUID eventId, String consumerGroup, String eventType) {
        return jdbc.update("""
                insert into processed_events (event_id, consumer_group, event_type)
                values (:eventId, :group, :type)
                on conflict (event_id, consumer_group) do nothing
                """, new MapSqlParameterSource()
                .addValue("eventId", eventId).addValue("group", consumerGroup).addValue("type", eventType)) == 1;
    }

    // ---- sales ------------------------------------------------------------------------------

    public void addOrderPlaced(LocalDate day, String currency, BigDecimal gross) {
        jdbc.update("""
                insert into fact_daily_sales as f (report_date, currency, orders_placed_count, gross_order_value)
                values (:day, :currency, 1, :gross)
                on conflict (report_date, currency) do update set
                    orders_placed_count = f.orders_placed_count + 1,
                    gross_order_value = f.gross_order_value + excluded.gross_order_value,
                    updated_at = now()
                """, new MapSqlParameterSource().addValue("day", day)
                .addValue("currency", currency).addValue("gross", gross));
    }

    public void addOrderCancelled(LocalDate day, String currency) {
        jdbc.update("""
                insert into fact_daily_sales as f (report_date, currency, orders_cancelled_count)
                values (:day, :currency, 1)
                on conflict (report_date, currency) do update set
                    orders_cancelled_count = f.orders_cancelled_count + 1,
                    updated_at = now()
                """, new MapSqlParameterSource().addValue("day", day).addValue("currency", currency));
    }

    public void addCaptured(LocalDate day, String currency, BigDecimal amount) {
        jdbc.update("""
                insert into fact_daily_sales as f (report_date, currency, reconciled_captured_value)
                values (:day, :currency, :amount)
                on conflict (report_date, currency) do update set
                    reconciled_captured_value = f.reconciled_captured_value + excluded.reconciled_captured_value,
                    updated_at = now()
                """, new MapSqlParameterSource().addValue("day", day)
                .addValue("currency", currency).addValue("amount", amount));
    }

    public void addRefunded(LocalDate day, String currency, BigDecimal amount) {
        jdbc.update("""
                insert into fact_daily_sales as f (report_date, currency, refunded_value)
                values (:day, :currency, :amount)
                on conflict (report_date, currency) do update set
                    refunded_value = f.refunded_value + excluded.refunded_value,
                    updated_at = now()
                """, new MapSqlParameterSource().addValue("day", day)
                .addValue("currency", currency).addValue("amount", amount));
    }

    public void addProductSale(LocalDate day, UUID productId, String condition, String category,
                               int units, BigDecimal revenue) {
        jdbc.update("""
                insert into fact_product_performance as f
                    (report_date, product_id, condition_type, category, units_sold, gross_revenue)
                values (:day, :product, :condition, :category, :units, :revenue)
                on conflict (report_date, product_id, condition_type) do update set
                    units_sold = f.units_sold + excluded.units_sold,
                    gross_revenue = f.gross_revenue + excluded.gross_revenue,
                    category = case when excluded.category = 'UNKNOWN' then f.category else excluded.category end,
                    updated_at = now()
                """, new MapSqlParameterSource().addValue("day", day).addValue("product", productId)
                .addValue("condition", condition).addValue("category", category)
                .addValue("units", units).addValue("revenue", revenue));
    }

    public void addProductCancelled(LocalDate day, UUID productId, String condition, String category, int units) {
        jdbc.update("""
                insert into fact_product_performance as f
                    (report_date, product_id, condition_type, category, units_cancelled)
                values (:day, :product, :condition, :category, :units)
                on conflict (report_date, product_id, condition_type) do update set
                    units_cancelled = f.units_cancelled + excluded.units_cancelled,
                    updated_at = now()
                """, new MapSqlParameterSource().addValue("day", day).addValue("product", productId)
                .addValue("condition", condition).addValue("category", category).addValue("units", units));
    }

    // ---- inventory / refurbishment ----------------------------------------------------------

    public void addInventoryReceived(LocalDate day, UUID productId, int units, Instant at) {
        jdbc.update("""
                insert into fact_inventory_snapshots as f
                    (snapshot_date, product_id, received_quantity, last_received_at)
                values (:day, :product, :units, :at)
                on conflict (snapshot_date, product_id) do update set
                    received_quantity = f.received_quantity + excluded.received_quantity,
                    last_received_at = greatest(f.last_received_at, excluded.last_received_at),
                    updated_at = now()
                """, new MapSqlParameterSource().addValue("day", day).addValue("product", productId)
                .addValue("units", units).addValue("at", ts(at)));
    }

    public void setAvailableQuantity(LocalDate day, UUID productId, int available) {
        jdbc.update("""
                insert into fact_inventory_snapshots as f (snapshot_date, product_id, available_quantity)
                values (:day, :product, :available)
                on conflict (snapshot_date, product_id) do update set
                    available_quantity = excluded.available_quantity,
                    updated_at = now()
                """, new MapSqlParameterSource().addValue("day", day)
                .addValue("product", productId).addValue("available", available));
    }

    /** column must be one of the three counters; it is whitelisted, never user input. */
    public void addRefurbishmentMetric(LocalDate day, RefurbCounter counter) {
        String column = counter.column;
        jdbc.update("insert into fact_refurbishment_metrics as f (metric_date, " + column + ") values (:day, 1) "
                + "on conflict (metric_date) do update set " + column + " = f." + column + " + 1, updated_at = now()",
                new MapSqlParameterSource().addValue("day", day));
    }

    public enum RefurbCounter {
        INTAKE("intake_count"), PASSED("quality_passed_count"), REJECTED("quality_rejected_count");

        private final String column;

        RefurbCounter(String column) {
            this.column = column;
        }
    }

    // ---- partners / procurement -------------------------------------------------------------

    public void addPurchaseOrder(UUID partnerId, String currency, BigDecimal value, int units) {
        jdbc.update("""
                insert into fact_procurement_partner_summary as f
                    (partner_id, currency, purchase_orders_count, ordered_units, payable_value)
                values (:partner, :currency, 1, :units, :value)
                on conflict (partner_id) do update set
                    purchase_orders_count = f.purchase_orders_count + 1,
                    ordered_units = f.ordered_units + excluded.ordered_units,
                    payable_value = f.payable_value + excluded.payable_value,
                    updated_at = now()
                """, new MapSqlParameterSource().addValue("partner", partnerId).addValue("currency", currency)
                .addValue("units", units).addValue("value", value));
    }

    public void addGoodsReceived(UUID partnerId, int units) {
        jdbc.update("""
                insert into fact_procurement_partner_summary as f
                    (partner_id, goods_received_count, received_units)
                values (:partner, 1, :units)
                on conflict (partner_id) do update set
                    goods_received_count = f.goods_received_count + 1,
                    received_units = f.received_units + excluded.received_units,
                    updated_at = now()
                """, new MapSqlParameterSource().addValue("partner", partnerId).addValue("units", units));
    }

    public void addPartnerPayout(UUID partnerId, String currency, BigDecimal amount, Instant at) {
        jdbc.update("""
                insert into fact_procurement_partner_summary as f
                    (partner_id, currency, paid_value, last_payout_at)
                values (:partner, :currency, :amount, :at)
                on conflict (partner_id) do update set
                    paid_value = f.paid_value + excluded.paid_value,
                    last_payout_at = greatest(f.last_payout_at, excluded.last_payout_at),
                    updated_at = now()
                """, new MapSqlParameterSource().addValue("partner", partnerId).addValue("currency", currency)
                .addValue("amount", amount).addValue("at", ts(at)));
    }

    public void setPartnerApproved(UUID partnerId, Instant at) {
        jdbc.update("""
                insert into fact_procurement_partner_summary as f (partner_id, approved_at)
                values (:partner, :at)
                on conflict (partner_id) do update set
                    approved_at = coalesce(f.approved_at, excluded.approved_at),
                    updated_at = now()
                """, new MapSqlParameterSource().addValue("partner", partnerId).addValue("at", ts(at)));
    }

    // ---- repairs ----------------------------------------------------------------------------

    /** State upsert; out-of-order safe: status only moves forward in event time. */
    public void upsertRepair(UUID repairJobId, Instant bookedAt, String status, UUID technicianId,
                             String estimateDecision, Instant completedAt, Instant cancelledAt, Instant eventAt) {
        jdbc.update("""
                insert into fact_repair_operations as f
                    (repair_job_id, booked_at, status, technician_id, estimate_decision,
                     completed_at, cancelled_at, last_event_at)
                values (:id, :bookedAt, coalesce(:status, 'UNKNOWN'), :tech, :decision,
                        :completedAt, :cancelledAt, :eventAt)
                on conflict (repair_job_id) do update set
                    booked_at = coalesce(f.booked_at, excluded.booked_at),
                    technician_id = coalesce(excluded.technician_id, f.technician_id),
                    estimate_decision = coalesce(excluded.estimate_decision, f.estimate_decision),
                    completed_at = coalesce(f.completed_at, excluded.completed_at),
                    cancelled_at = coalesce(f.cancelled_at, excluded.cancelled_at),
                    status = case when excluded.status <> 'UNKNOWN' and excluded.last_event_at >= f.last_event_at
                                  then excluded.status else f.status end,
                    last_event_at = greatest(f.last_event_at, excluded.last_event_at),
                    updated_at = now()
                """, new MapSqlParameterSource().addValue("id", repairJobId).addValue("bookedAt", ts(bookedAt))
                .addValue("status", status).addValue("tech", technicianId)
                .addValue("decision", estimateDecision).addValue("completedAt", ts(completedAt))
                .addValue("cancelledAt", ts(cancelledAt)).addValue("eventAt", ts(eventAt)));
    }

    // ---- support ----------------------------------------------------------------------------

    /** status: OPEN | ESCALATED | RESOLVED. A status never moves backwards (OPEN < ESCALATED < RESOLVED). */
    public void upsertSupportTicket(UUID ticketId, String category, String priority, String status,
                                    Instant createdAt, Instant slaDueAt, boolean escalated, Instant resolvedAt) {
        jdbc.update("""
                insert into fact_support_sla_metrics as f
                    (ticket_id, category, priority, status, created_at, sla_due_at, escalated, resolved_at)
                values (:id, :category, :priority, :status, :createdAt, :slaDueAt, :escalated, :resolvedAt)
                on conflict (ticket_id) do update set
                    category = coalesce(excluded.category, f.category),
                    priority = coalesce(excluded.priority, f.priority),
                    sla_due_at = coalesce(excluded.sla_due_at, f.sla_due_at),
                    created_at = least(f.created_at, excluded.created_at),
                    escalated = f.escalated or excluded.escalated,
                    resolved_at = coalesce(f.resolved_at, excluded.resolved_at),
                    status = case
                        when (case excluded.status when 'RESOLVED' then 3 when 'ESCALATED' then 2 else 1 end)
                           > (case f.status when 'RESOLVED' then 3 when 'ESCALATED' then 2 else 1 end)
                        then excluded.status else f.status end,
                    updated_at = now()
                """, new MapSqlParameterSource().addValue("id", ticketId).addValue("category", category)
                .addValue("priority", priority).addValue("status", status).addValue("createdAt", ts(createdAt))
                .addValue("slaDueAt", ts(slaDueAt)).addValue("escalated", escalated)
                .addValue("resolvedAt", ts(resolvedAt)));
    }
}
