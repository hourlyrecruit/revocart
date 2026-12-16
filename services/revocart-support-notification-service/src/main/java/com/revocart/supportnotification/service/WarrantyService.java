package com.revocart.supportnotification.service;

import com.revocart.supportnotification.client.PaymentInternalClient;
import com.revocart.supportnotification.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class WarrantyService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final Set<String> APPOINTMENT_MODES = Set.of("HOME_COURIER_PICKUP", "STORE_HANDOVER", "INSPECTION");
    private static final Set<String> INSPECTION_OUTCOMES = Set.of("PASSED", "FAILED", "NEEDS_FURTHER_REVIEW");
    private static final Set<String> RESOLUTIONS = Set.of("REPAIR", "REPLACEMENT", "REFUND", "REJECTION");

    private final JdbcTemplate jdbc;
    private final PaymentInternalClient paymentClient;
    private final NotificationService notificationService;

    public WarrantyService(JdbcTemplate jdbc, PaymentInternalClient paymentClient,
                           NotificationService notificationService) {
        this.jdbc = jdbc;
        this.paymentClient = paymentClient;
        this.notificationService = notificationService;
    }

    @Transactional
    public PolicyResponse createPolicy(UUID actorId, PolicyRequest request) {
        if (request == null || request.categoryId() == null || request.effectiveFrom() == null
                || request.warrantyMonths() == null || request.warrantyMonths() <= 0
                || request.policyText() == null || request.policyText().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Category, effective date, positive warranty months and policy text are required.");
        }
        LocalDate from = parseDate(request.effectiveFrom());
        LocalDate to = parseDate(request.effectiveTo());
        if (to != null && to.isBefore(from)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Warranty policy effective-to date cannot be before effective-from date.");
        }
        Integer current = jdbc.queryForObject(
                "SELECT COALESCE(MAX(version), 0) FROM warranty_policies WHERE category_id = ?",
                Integer.class, request.categoryId());
        int version = (current == null ? 0 : current) + 1;
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO warranty_policies (id, category_id, version, effective_from, effective_to,
                    warranty_months, policy_text, active, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, TRUE, ?, NOW())
                """, id, request.categoryId(), version, from, to, request.warrantyMonths(),
                request.policyText().trim(), actorId);
        return getPolicy(id);
    }

    @Transactional
    public PolicyResponse setPolicyActive(UUID actorId, UUID policyId, boolean active) {
        getPolicy(policyId);
        jdbc.update("UPDATE warranty_policies SET active = ? WHERE id = ?", active, policyId);
        return getPolicy(policyId);
    }

    @Transactional(readOnly = true)
    public List<PolicyResponse> listPolicies(UUID categoryId) {
        if (categoryId != null) {
            return jdbc.query("SELECT * FROM warranty_policies WHERE category_id = ? ORDER BY version DESC",
                    (rs, n) -> mapPolicy(rs), categoryId);
        }
        return jdbc.query("SELECT * FROM warranty_policies ORDER BY category_id, version DESC",
                (rs, n) -> mapPolicy(rs));
    }

    @Transactional(readOnly = true)
    public PolicyResponse getPolicy(UUID id) {
        List<PolicyResponse> rows = jdbc.query("SELECT * FROM warranty_policies WHERE id = ?",
                (rs, n) -> mapPolicy(rs), id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "WARRANTY_POLICY_NOT_FOUND",
                    "Warranty policy was not found.");
        }
        return rows.get(0);
    }

    @Transactional(readOnly = true)
    public PolicyResponse effectivePolicy(UUID categoryId, String date) {
        LocalDate effectiveDate = date == null || date.isBlank() ? LocalDate.now() : parseDate(date);
        PolicyRow row = findPolicy(categoryId, effectiveDate);
        if (row == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "WARRANTY_POLICY_NOT_FOUND",
                    "No warranty policy is effective for this category and date.");
        }
        return toPolicyResponse(row);
    }

    @Transactional
    public EntitlementResponse createEntitlementInternal(EntitlementRequest request) {
        if (request == null || request.orderId() == null || request.orderItemId() == null
                || request.userId() == null || request.productId() == null || request.categoryId() == null
                || request.purchaseDate() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Order, item, user, product, category and purchase date are required.");
        }
        Long existing = jdbc.queryForObject(
                "SELECT COUNT(*) FROM warranty_entitlements WHERE order_item_id = ?",
                Long.class, request.orderItemId());
        if (existing != null && existing > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "ENTITLEMENT_EXISTS",
                    "Warranty entitlement already exists for this order item.");
        }
        LocalDate purchaseDate = parseDate(request.purchaseDate());
        PolicyRow policy = findPolicy(request.categoryId(), purchaseDate);
        if (policy == null) {
            throw new ApiException(HttpStatus.CONFLICT, "WARRANTY_POLICY_NOT_FOUND",
                    "No warranty policy was effective on the purchase date.");
        }
        UUID id = UUID.randomUUID();
        LocalDate expiresAt = purchaseDate.plusMonths(policy.warrantyMonths());
        jdbc.update("""
                INSERT INTO warranty_entitlements (id, order_id, order_item_id, user_id, product_id, category_id,
                    policy_id, policy_version, purchase_date, starts_at, expires_at, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW())
                """, id, request.orderId(), request.orderItemId(), request.userId(), request.productId(),
                request.categoryId(), policy.id(), policy.version(), purchaseDate, purchaseDate, expiresAt);
        return getEntitlement(id);
    }

    @Transactional(readOnly = true)
    public List<EntitlementResponse> listOwnEntitlements(UUID userId) {
        return jdbc.query("""
                SELECT * FROM warranty_entitlements WHERE user_id = ? ORDER BY expires_at DESC
                """, (rs, n) -> mapEntitlement(rs), userId);
    }

    @Transactional
    public ClaimDetail createClaim(UUID userId, CreateClaimRequest request) {
        if (request == null || request.entitlementId() == null || request.issueDescription() == null
                || request.issueDescription().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Entitlement and issue description are required.");
        }
        EntitlementResponse entitlement = getEntitlement(request.entitlementId());
        if (!entitlement.userId().equals(userId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ENTITLEMENT_NOT_FOUND",
                    "Warranty entitlement was not found.");
        }
        if (LocalDate.now().isAfter(entitlement.expiresAt())) {
            throw new ApiException(HttpStatus.CONFLICT, "WARRANTY_EXPIRED",
                    "Warranty entitlement has expired.");
        }
        Long open = jdbc.queryForObject("""
                SELECT COUNT(*) FROM warranty_claims
                WHERE entitlement_id = ? AND status NOT IN ('REJECTED', 'CLOSED', 'CANCELLED')
                """, Long.class, entitlement.id());
        if (open != null && open > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "OPEN_WARRANTY_CLAIM_EXISTS",
                    "An open warranty claim already exists for this entitlement.");
        }
        UUID id = UUID.randomUUID();
        String reference = reference("RC-WAR");
        jdbc.update("""
                INSERT INTO warranty_claims (id, claim_reference, entitlement_id, user_id, issue_description,
                    status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, 'SUBMITTED', NOW(), NOW())
                """, id, reference, entitlement.id(), userId, request.issueDescription().trim());
        event(id, "CLAIM_SUBMITTED", userId, "BUYER", request.issueDescription().trim());
        notificationService.notifyBuyer(userId, "WARRANTY", "WARRANTY_CLAIM_SUBMITTED", "Warranty claim submitted",
                "Your warranty claim " + reference + " was submitted for review.", "WARRANTY_CLAIM", id,
                false, null, null, "warranty-submitted:" + id);
        return getClaim(id, userId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> listOwnClaims(UUID userId, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 100));
        int safePage = Math.max(0, page);
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM warranty_claims WHERE user_id = ?",
                Long.class, userId);
        long totalElements = total == null ? 0 : total;
        List<ClaimSummary> content = jdbc.query("""
                SELECT * FROM warranty_claims WHERE user_id = ? ORDER BY created_at DESC LIMIT ? OFFSET ?
                """, (rs, n) -> mapSummary(rs), userId, safeSize, safePage * safeSize);
        return page(content, safePage, safeSize, totalElements);
    }

    @Transactional(readOnly = true)
    public ClaimDetail getOwnClaim(UUID userId, UUID claimId) {
        return getClaim(claimId, userId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> listAdminClaims(String status, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 100));
        int safePage = Math.max(0, page);
        String where = status == null || status.isBlank() ? "" : " WHERE status = ?";
        Object[] params = status == null || status.isBlank() ? new Object[0]
                : new Object[]{status.trim().toUpperCase(Locale.ROOT)};
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM warranty_claims" + where, Long.class, params);
        long totalElements = total == null ? 0 : total;
        Object[] pageParams;
        if (params.length == 1) {
            pageParams = new Object[]{params[0], safeSize, safePage * safeSize};
        } else {
            pageParams = new Object[]{safeSize, safePage * safeSize};
        }
        List<ClaimSummary> content = jdbc.query(
                "SELECT * FROM warranty_claims" + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                (rs, n) -> mapSummary(rs), pageParams);
        return page(content, safePage, safeSize, totalElements);
    }

    @Transactional(readOnly = true)
    public ClaimDetail getAdminClaim(UUID claimId) {
        return getClaim(claimId, null);
    }

    @Transactional
    public ClaimDetail scheduleAppointment(UUID actorId, UUID claimId, AppointmentRequest request) {
        ClaimDetail current = getClaim(claimId, null);
        rejectClosed(current, "schedule an appointment");
        if (request == null || request.mode() == null || request.scheduledAt() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Mode and schedule time are required.");
        }
        String mode = request.mode().trim().toUpperCase(Locale.ROOT);
        if (!APPOINTMENT_MODES.contains(mode)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_APPOINTMENT_MODE",
                    "Mode must be HOME_COURIER_PICKUP, STORE_HANDOVER or INSPECTION.");
        }
        if (Set.of("HOME_COURIER_PICKUP", "INSPECTION").contains(mode) && isBlank(request.pickupAddress())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Pickup or inspection address is required for home visits.");
        }
        if ("STORE_HANDOVER".equals(mode) && request.storeId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Store is required for store handover.");
        }
        UUID appointmentId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO warranty_appointments (id, claim_id, mode, scheduled_at, store_id, pickup_address,
                    status, notes, created_at)
                VALUES (?, ?, ?, ?, ?, ?, 'SCHEDULED', ?, NOW())
                """, appointmentId, claimId, mode, Timestamp.from(request.scheduledAt().toInstant()),
                request.storeId(), blankToNull(request.pickupAddress()), blankToNull(request.notes()));
        jdbc.update("""
                UPDATE warranty_claims SET status = 'INSPECTION_SCHEDULED', updated_at = NOW()
                WHERE id = ?
                """, claimId);
        event(claimId, "APPOINTMENT_SCHEDULED", actorId, "ADMIN", mode + " at " + request.scheduledAt());
        notificationService.notifyBuyer(current.userId(), "WARRANTY", "WARRANTY_APPOINTMENT_SCHEDULED",
                "Warranty appointment scheduled", "An appointment for claim " + current.claimReference()
                        + " is scheduled on " + request.scheduledAt() + " (" + mode + ").",
                "WARRANTY_CLAIM", claimId, false, null, null, "warranty-appointment:" + appointmentId);
        return getClaim(claimId, null);
    }

    @Transactional
    public ClaimDetail recordInspection(UUID actorId, UUID claimId, InspectionRequest request) {
        ClaimDetail current = getClaim(claimId, null);
        rejectClosed(current, "inspect");
        if (!Set.of("SUBMITTED", "UNDER_REVIEW", "INSPECTION_SCHEDULED", "INSPECTED").contains(current.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_CLAIM_TRANSITION",
                    "Claim cannot be inspected in status " + current.status() + ".");
        }
        String outcome = request == null || request.outcome() == null ? ""
                : request.outcome().trim().toUpperCase(Locale.ROOT);
        if (!INSPECTION_OUTCOMES.contains(outcome)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_INSPECTION_OUTCOME",
                    "Outcome must be PASSED, FAILED or NEEDS_FURTHER_REVIEW.");
        }
        jdbc.update("""
                UPDATE warranty_claims SET status = 'INSPECTED', inspection_outcome = ?, inspection_notes = ?,
                    updated_at = NOW() WHERE id = ?
                """, outcome, blankToNull(request.notes()), claimId);
        jdbc.update("""
                UPDATE warranty_appointments SET status = 'COMPLETED'
                WHERE id = (SELECT id FROM warranty_appointments WHERE claim_id = ? ORDER BY scheduled_at DESC LIMIT 1)
                  AND status = 'SCHEDULED'
                """, claimId);
        event(claimId, "INSPECTION_RECORDED", actorId, "ADMIN", outcome
                + (isBlank(request.notes()) ? "" : ": " + request.notes().trim()));
        notificationService.notifyBuyer(current.userId(), "WARRANTY", "WARRANTY_INSPECTED",
                "Warranty inspection completed", "Inspection for claim " + current.claimReference()
                        + " completed with outcome " + outcome + ".", "WARRANTY_CLAIM", claimId,
                false, null, null, "warranty-inspected:" + claimId + ":" + outcome);
        return getClaim(claimId, null);
    }

    @Transactional
    public ClaimDetail resolveClaim(UUID actorId, UUID claimId, ResolutionRequest request) {
        ClaimDetail current = getClaim(claimId, null);
        rejectClosed(current, "resolve");
        if (!"INSPECTED".equals(current.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "INSPECTION_REQUIRED",
                    "Claim can be resolved only after inspection.");
        }
        String resolution = request == null || request.resolution() == null ? ""
                : request.resolution().trim().toUpperCase(Locale.ROOT);
        if (!RESOLUTIONS.contains(resolution)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_RESOLUTION",
                    "Resolution must be REPAIR, REPLACEMENT, REFUND or REJECTION.");
        }
        boolean additionalRequired = Boolean.TRUE.equals(request.additionalChargeRequired());
        BigDecimal additionalAmount = request.additionalChargeAmount() == null
                ? BigDecimal.ZERO : request.additionalChargeAmount().setScale(2, RoundingMode.HALF_UP);
        if (additionalAmount.compareTo(BigDecimal.ZERO) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Additional charge cannot be negative.");
        }
        if (!"REJECTION".equals(resolution)) {
            if (additionalRequired || additionalAmount.compareTo(BigDecimal.ZERO) > 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "ADDITIONAL_CHARGE_NOT_ALLOWED",
                        "Additional charges are not allowed for approved warranty claims.");
            }
            additionalRequired = false;
            additionalAmount = BigDecimal.ZERO;
        }
        String chargeStatus = additionalRequired && additionalAmount.compareTo(BigDecimal.ZERO) > 0
                ? "PENDING" : "NOT_REQUIRED";
        BigDecimal refundAmount = request.refundAmount() == null ? BigDecimal.ZERO
                : request.refundAmount().setScale(2, RoundingMode.HALF_UP);
        if (refundAmount.compareTo(BigDecimal.ZERO) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Refund amount cannot be negative.");
        }
        String status = switch (resolution) {
            case "REPAIR" -> "REPAIR_IN_PROGRESS";
            case "REPLACEMENT" -> "REPLACED";
            case "REFUND" -> "APPROVED";
            default -> "REJECTED";
        };
        jdbc.update("""
                UPDATE warranty_claims SET status = ?, resolution = ?, resolution_notes = ?,
                    additional_charge_required = ?, additional_charge_amount = ?, additional_charge_status = ?,
                    refund_amount = ?, updated_at = NOW()
                WHERE id = ?
                """, status, resolution, blankToNull(request.resolutionNotes()), additionalRequired,
                additionalAmount, chargeStatus, refundAmount, claimId);
        event(claimId, "CLAIM_RESOLVED", actorId, "ADMIN", resolution
                + (isBlank(request.resolutionNotes()) ? "" : ": " + request.resolutionNotes().trim()));
        notificationService.notifyBuyer(current.userId(), "WARRANTY", "WARRANTY_RESOLVED",
                "Warranty claim resolved", "Claim " + current.claimReference() + " was resolved with outcome "
                        + resolution + ".", "WARRANTY_CLAIM", claimId, false, null, null,
                "warranty-resolved:" + claimId + ":" + resolution);
        return getClaim(claimId, null);
    }

    @Transactional
    public ClaimDetail updateAdditionalCharge(UUID actorId, UUID claimId, String status) {
        ClaimDetail current = getClaim(claimId, null);
        String target = status == null ? "" : status.trim().toUpperCase(Locale.ROOT);
        if (!Set.of("PAID", "WAIVED", "PENDING").contains(target)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CHARGE_STATUS",
                    "Additional charge status must be PENDING, PAID or WAIVED.");
        }
        if (!current.additionalChargeRequired()) {
            throw new ApiException(HttpStatus.CONFLICT, "ADDITIONAL_CHARGE_NOT_REQUIRED",
                    "Claim does not have an additional charge.");
        }
        if (!"REJECTION".equals(current.resolution())) {
            throw new ApiException(HttpStatus.CONFLICT, "ADDITIONAL_CHARGE_NOT_ALLOWED",
                    "Additional charges are only allowed for rejected claims.");
        }
        jdbc.update("""
                UPDATE warranty_claims SET additional_charge_status = ?, updated_at = NOW() WHERE id = ?
                """, target, claimId);
        event(claimId, "ADDITIONAL_CHARGE_" + target, actorId, "ADMIN",
                "Additional charge status set to " + target + ".");
        return getClaim(claimId, null);
    }

    public ClaimDetail processRefund(UUID actorId, UUID claimId) {
        ClaimDetail current = getClaim(claimId, null);
        if (!"REFUND".equals(current.resolution()) || !"APPROVED".equals(current.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "REFUND_NOT_READY",
                    "Claim must be an approved refund resolution.");
        }
        if (current.refundAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ApiException(HttpStatus.CONFLICT, "REFUND_AMOUNT_REQUIRED",
                    "Refund amount must be greater than zero.");
        }
        EntitlementResponse entitlement = getEntitlement(current.entitlementId());
        Map<String, Object> response = paymentClient.createRefund(null, entitlement.orderId(),
                current.refundAmount(), "Warranty claim " + current.claimReference(),
                "warranty:" + claimId, actorId);
        String paymentStatus = response.get("status") == null ? "PROCESSING"
                : String.valueOf(response.get("status")).toUpperCase(Locale.ROOT);
        boolean completed = "COMPLETED".equals(paymentStatus);
        if (completed) {
            jdbc.update("""
                    UPDATE warranty_claims SET status = 'REFUNDED', updated_at = NOW() WHERE id = ?
                    """, claimId);
        }
        event(claimId, "WARRANTY_REFUND_" + (completed ? "COMPLETED" : "INITIATED"), actorId, "ADMIN",
                "Refund amount " + current.refundAmount() + ", reference "
                        + (response.get("refundReference") == null ? "" : response.get("refundReference")));
        notificationService.notifyBuyer(current.userId(), "WARRANTY", "WARRANTY_REFUND_" + (completed ? "COMPLETED" : "INITIATED"),
                "Warranty refund update", "Refund for claim " + current.claimReference() + " is "
                        + (completed ? "completed." : "in progress."), "WARRANTY_CLAIM", claimId,
                completed, null, null, "warranty-refund:" + claimId + ":" + paymentStatus);
        return getClaim(claimId, null);
    }

    @Transactional
    public ClaimDetail recordCost(UUID actorId, UUID claimId, CostRequest request) {
        ClaimDetail current = getClaim(claimId, null);
        if (request == null || request.costAmount() == null || request.costAmount().compareTo(BigDecimal.ZERO) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "A non-negative warranty cost amount is required.");
        }
        if ("REJECTION".equals(current.resolution()) && !current.additionalChargeRequired()) {
            // Rejected claims may still record inspection or handling cost.
        }
        if (!current.additionalChargeRequired() && current.additionalChargeAmount().compareTo(BigDecimal.ZERO) > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "ADDITIONAL_CHARGE_NOT_ALLOWED",
                    "Additional charges cannot be applied to approved claims.");
        }
        jdbc.update("""
                UPDATE warranty_claims SET cost_amount = ?, cost_notes = ?, updated_at = NOW() WHERE id = ?
                """, request.costAmount().setScale(2, RoundingMode.HALF_UP), blankToNull(request.costNotes()), claimId);
        event(claimId, "COST_RECORDED", actorId, "ADMIN", "Warranty cost recorded: " + request.costAmount());
        return getClaim(claimId, null);
    }

    @Transactional
    public ClaimDetail closeClaim(UUID actorId, UUID claimId) {
        ClaimDetail current = getClaim(claimId, null);
        if ("CLOSED".equals(current.status()) || "CANCELLED".equals(current.status())) {
            return current;
        }
        if ("REPAIR_IN_PROGRESS".equals(current.status())) {
            jdbc.update("UPDATE warranty_claims SET status = 'CLOSED', closed_at = NOW(), updated_at = NOW() WHERE id = ?",
                    claimId);
        } else if (Set.of("REPLACED", "REFUNDED", "REJECTED").contains(current.status())) {
            jdbc.update("UPDATE warranty_claims SET status = 'CLOSED', closed_at = NOW(), updated_at = NOW() WHERE id = ?",
                    claimId);
        } else {
            throw new ApiException(HttpStatus.CONFLICT, "CLAIM_NOT_CLOSABLE",
                    "Claim cannot be closed in status " + current.status() + ".");
        }
        event(claimId, "CLAIM_CLOSED", actorId, "ADMIN", "Warranty claim closed.");
        return getClaim(claimId, null);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> report(String from, String to) {
        LocalDate fromDate = isBlank(from) ? null : parseDate(from);
        LocalDate toDate = isBlank(to) ? null : parseDate(to);
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        List<Object> params = new ArrayList<>();
        if (fromDate != null) {
            where.append(" AND created_at >= ?");
            params.add(Timestamp.from(fromDate.atStartOfDay().toInstant(java.time.ZoneOffset.UTC)));
        }
        if (toDate != null) {
            where.append(" AND created_at < ?");
            params.add(Timestamp.from(toDate.plusDays(1).atStartOfDay().toInstant(java.time.ZoneOffset.UTC)));
        }
        Long totalClaims = jdbc.queryForObject("SELECT COUNT(*) FROM warranty_claims" + where,
                Long.class, params.toArray());
        BigDecimal totalCost = jdbc.queryForObject(
                "SELECT COALESCE(SUM(cost_amount), 0) FROM warranty_claims" + where,
                BigDecimal.class, params.toArray());
        BigDecimal additionalChargesRecovered = jdbc.queryForObject("""
                SELECT COALESCE(SUM(additional_charge_amount), 0) FROM warranty_claims
                WHERE additional_charge_status = 'PAID'
                """ + where, BigDecimal.class, params.toArray());
        BigDecimal refunds = jdbc.queryForObject("""
                SELECT COALESCE(SUM(refund_amount), 0) FROM warranty_claims
                WHERE resolution = 'REFUND' AND status IN ('REFUNDED', 'CLOSED')
                """ + where, BigDecimal.class, params.toArray());
        List<Map<String, Object>> byResolution = jdbc.query("""
                SELECT COALESCE(resolution, 'PENDING') AS resolution, COUNT(*) AS claim_count,
                       COALESCE(SUM(cost_amount), 0) AS cost_amount, COALESCE(SUM(refund_amount), 0) AS refund_amount
                FROM warranty_claims
                """ + where + " GROUP BY COALESCE(resolution, 'PENDING') ORDER BY resolution",
                (rs, n) -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("resolution", rs.getString("resolution"));
                    row.put("claimCount", rs.getLong("claim_count"));
                    row.put("costAmount", rs.getBigDecimal("cost_amount"));
                    row.put("refundAmount", rs.getBigDecimal("refund_amount"));
                    return row;
                }, params.toArray());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totalClaims", totalClaims == null ? 0 : totalClaims);
        result.put("warrantyCostTotal", totalCost == null ? BigDecimal.ZERO : totalCost);
        result.put("additionalChargesRecovered", additionalChargesRecovered == null ? BigDecimal.ZERO : additionalChargesRecovered);
        result.put("warrantyRefundTotal", refunds == null ? BigDecimal.ZERO : refunds);
        result.put("byResolution", byResolution);
        return result;
    }

    private ClaimDetail getClaim(UUID claimId, UUID ownerFilter) {
        List<ClaimDetail> rows = jdbc.query("SELECT * FROM warranty_claims WHERE id = ?",
                (rs, n) -> mapDetail(rs), claimId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "WARRANTY_CLAIM_NOT_FOUND", "Warranty claim was not found.");
        }
        ClaimDetail detail = rows.get(0);
        if (ownerFilter != null && !detail.userId().equals(ownerFilter)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "WARRANTY_CLAIM_NOT_FOUND", "Warranty claim was not found.");
        }
        List<Map<String, Object>> events = jdbc.query("""
                SELECT * FROM warranty_claim_events WHERE claim_id = ? ORDER BY occurred_at ASC
                """, (rs, n) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("eventType", rs.getString("event_type"));
            row.put("notes", rs.getString("notes"));
            row.put("actorId", rs.getObject("actor_id", UUID.class));
            row.put("actorRole", rs.getString("actor_role"));
            row.put("occurredAt", toInstant(rs.getTimestamp("occurred_at")));
            return row;
        }, claimId);
        List<Map<String, Object>> appointments = jdbc.query("""
                SELECT * FROM warranty_appointments WHERE claim_id = ? ORDER BY scheduled_at DESC
                """, (rs, n) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", rs.getObject("id", UUID.class));
            row.put("mode", rs.getString("mode"));
            row.put("scheduledAt", toInstant(rs.getTimestamp("scheduled_at")));
            row.put("storeId", rs.getObject("store_id", UUID.class));
            row.put("pickupAddress", rs.getString("pickup_address"));
            row.put("status", rs.getString("status"));
            row.put("notes", rs.getString("notes"));
            return row;
        }, claimId);
        return new ClaimDetail(detail.id(), detail.claimReference(), detail.entitlementId(), detail.userId(),
                detail.issueDescription(), detail.status(), detail.resolution(), detail.resolutionNotes(),
                detail.inspectionOutcome(), detail.inspectionNotes(), detail.additionalChargeRequired(),
                detail.additionalChargeAmount(), detail.additionalChargeStatus(), detail.refundAmount(),
                detail.costAmount(), detail.costNotes(), detail.createdAt(), detail.updatedAt(),
                detail.closedAt(), events, appointments);
    }

    private void rejectClosed(ClaimDetail claim, String action) {
        if (Set.of("CLOSED", "CANCELLED", "REJECTED", "REPLACED", "REFUNDED").contains(claim.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_CLAIM_TRANSITION",
                    "Cannot " + action + " a claim in status " + claim.status() + ".");
        }
    }

    private EntitlementResponse getEntitlement(UUID id) {
        List<EntitlementResponse> rows = jdbc.query("SELECT * FROM warranty_entitlements WHERE id = ?",
                (rs, n) -> mapEntitlement(rs), id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ENTITLEMENT_NOT_FOUND",
                    "Warranty entitlement was not found.");
        }
        return rows.get(0);
    }

    private PolicyRow findPolicy(UUID categoryId, LocalDate date) {
        List<PolicyRow> rows = jdbc.query("""
                SELECT * FROM warranty_policies
                WHERE category_id = ? AND active = TRUE AND effective_from <= ?
                  AND (effective_to IS NULL OR effective_to >= ?)
                ORDER BY effective_from DESC, version DESC LIMIT 1
                """, (rs, n) -> mapPolicyRow(rs), categoryId, date, date);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private void event(UUID claimId, String type, UUID actorId, String role, String notes) {
        jdbc.update("""
                INSERT INTO warranty_claim_events (id, claim_id, event_type, notes, actor_id, actor_role, occurred_at)
                VALUES (?, ?, ?, ?, ?, ?, NOW())
                """, UUID.randomUUID(), claimId, type, notes, actorId, role);
    }

    private PolicyRow mapPolicyRow(ResultSet rs) throws SQLException {
        return new PolicyRow(rs.getObject("id", UUID.class), rs.getObject("category_id", UUID.class),
                rs.getInt("version"), rs.getObject("effective_from", LocalDate.class),
                rs.getObject("effective_to", LocalDate.class), rs.getInt("warranty_months"),
                rs.getString("policy_text"), rs.getBoolean("active"),
                rs.getObject("created_by", UUID.class), toInstant(rs.getTimestamp("created_at")));
    }

    private PolicyResponse mapPolicy(ResultSet rs) throws SQLException {
        return toPolicyResponse(mapPolicyRow(rs));
    }

    private PolicyResponse toPolicyResponse(PolicyRow row) {
        return new PolicyResponse(row.id(), row.categoryId(), row.version(), row.effectiveFrom(),
                row.effectiveTo(), row.warrantyMonths(), row.policyText(), row.active(),
                row.createdBy(), row.createdAt());
    }

    private EntitlementResponse mapEntitlement(ResultSet rs) throws SQLException {
        return new EntitlementResponse(rs.getObject("id", UUID.class), rs.getObject("order_id", UUID.class),
                rs.getObject("order_item_id", UUID.class), rs.getObject("user_id", UUID.class),
                rs.getObject("product_id", UUID.class), rs.getObject("category_id", UUID.class),
                rs.getObject("policy_id", UUID.class), rs.getInt("policy_version"),
                rs.getObject("purchase_date", LocalDate.class), rs.getObject("starts_at", LocalDate.class),
                rs.getObject("expires_at", LocalDate.class), toInstant(rs.getTimestamp("created_at")));
    }

    private ClaimSummary mapSummary(ResultSet rs) throws SQLException {
        return new ClaimSummary(rs.getObject("id", UUID.class), rs.getString("claim_reference"),
                rs.getObject("entitlement_id", UUID.class), rs.getObject("user_id", UUID.class),
                rs.getString("issue_description"), rs.getString("status"), rs.getString("resolution"),
                rs.getBigDecimal("refund_amount"), rs.getBigDecimal("cost_amount"),
                toInstant(rs.getTimestamp("created_at")), toInstant(rs.getTimestamp("updated_at")));
    }

    private ClaimDetail mapDetail(ResultSet rs) throws SQLException {
        return new ClaimDetail(rs.getObject("id", UUID.class), rs.getString("claim_reference"),
                rs.getObject("entitlement_id", UUID.class), rs.getObject("user_id", UUID.class),
                rs.getString("issue_description"), rs.getString("status"), rs.getString("resolution"),
                rs.getString("resolution_notes"), rs.getString("inspection_outcome"),
                rs.getString("inspection_notes"), rs.getBoolean("additional_charge_required"),
                rs.getBigDecimal("additional_charge_amount"), rs.getString("additional_charge_status"),
                rs.getBigDecimal("refund_amount"), rs.getBigDecimal("cost_amount"), rs.getString("cost_notes"),
                toInstant(rs.getTimestamp("created_at")), toInstant(rs.getTimestamp("updated_at")),
                toInstant(rs.getTimestamp("closed_at")), List.of(), List.of());
    }

    private Map<String, Object> page(Object content, int page, int size, long total) {
        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / size);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("content", content);
        result.put("page", page);
        result.put("size", size);
        result.put("totalElements", total);
        result.put("totalPages", totalPages);
        result.put("first", page == 0);
        result.put("last", totalPages == 0 || page >= totalPages - 1);
        return result;
    }

    private LocalDate parseDate(String value) {
        if (isBlank(value)) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (RuntimeException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATE", "Date must use ISO yyyy-MM-dd format.");
        }
    }

    private String reference(String prefix) {
        return prefix + "-" + LocalDate.now().format(DATE_FMT) + "-"
                + UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT);
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    private record PolicyRow(UUID id, UUID categoryId, int version, LocalDate effectiveFrom, LocalDate effectiveTo,
                             int warrantyMonths, String policyText, boolean active, UUID createdBy, Instant createdAt) {
    }

    public record PolicyRequest(UUID categoryId, String effectiveFrom, String effectiveTo, Integer warrantyMonths,
                                String policyText) {
    }

    public record PolicyResponse(UUID id, UUID categoryId, int version, LocalDate effectiveFrom,
                                 LocalDate effectiveTo, int warrantyMonths, String policyText, boolean active,
                                 UUID createdBy, Instant createdAt) {
    }

    public record EntitlementRequest(UUID orderId, UUID orderItemId, UUID userId, UUID productId, UUID categoryId,
                                     String purchaseDate) {
    }

    public record EntitlementResponse(UUID id, UUID orderId, UUID orderItemId, UUID userId, UUID productId,
                                      UUID categoryId, UUID policyId, int policyVersion, LocalDate purchaseDate,
                                      LocalDate startsAt, LocalDate expiresAt, Instant createdAt) {
    }

    public record CreateClaimRequest(UUID entitlementId, String issueDescription) {
    }

    public record AppointmentRequest(String mode, OffsetDateTime scheduledAt, UUID storeId, String pickupAddress,
                                     String notes) {
    }

    public record InspectionRequest(String outcome, String notes) {
    }

    public record ResolutionRequest(String resolution, String resolutionNotes, Boolean additionalChargeRequired,
                                    BigDecimal additionalChargeAmount, BigDecimal refundAmount) {
    }

    public record CostRequest(BigDecimal costAmount, String costNotes) {
    }

    public record ClaimSummary(UUID id, String claimReference, UUID entitlementId, UUID userId,
                               String issueDescription, String status, String resolution, BigDecimal refundAmount,
                               BigDecimal costAmount, Instant createdAt, Instant updatedAt) {
    }

    public record ClaimDetail(UUID id, String claimReference, UUID entitlementId, UUID userId,
                              String issueDescription, String status, String resolution, String resolutionNotes,
                              String inspectionOutcome, String inspectionNotes, boolean additionalChargeRequired,
                              BigDecimal additionalChargeAmount, String additionalChargeStatus,
                              BigDecimal refundAmount, BigDecimal costAmount, String costNotes,
                              Instant createdAt, Instant updatedAt, Instant closedAt,
                              List<Map<String, Object>> events, List<Map<String, Object>> appointments) {
    }
}
