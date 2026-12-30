package com.revocart.supportnotification.repository;

import com.revocart.supportnotification.dto.request.AppointmentRequest;
import com.revocart.supportnotification.dto.request.CreateNotificationRequest;
import com.revocart.supportnotification.dto.request.CostRequest;
import com.revocart.supportnotification.dto.request.CreateClaimRequest;
import com.revocart.supportnotification.dto.request.EntitlementRequest;
import com.revocart.supportnotification.dto.request.InspectionRequest;
import com.revocart.supportnotification.dto.request.PolicyRequest;
import com.revocart.supportnotification.dto.request.ResolutionRequest;
import com.revocart.supportnotification.dto.response.ClaimDetail;
import com.revocart.supportnotification.dto.response.ClaimSummary;
import com.revocart.supportnotification.dto.response.EntitlementResponse;
import com.revocart.supportnotification.dto.response.PolicyResponse;
import com.revocart.supportnotification.service.NotificationService;

import com.revocart.supportnotification.client.PaymentInternalClient;
import com.revocart.supportnotification.exception.ApiException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.Tuple;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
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

@Repository
public class WarrantyRepository {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final Set<String> APPOINTMENT_MODES = Set.of("HOME_COURIER_PICKUP", "STORE_HANDOVER", "INSPECTION");
    private static final Set<String> INSPECTION_OUTCOMES = Set.of("PASSED", "FAILED", "NEEDS_FURTHER_REVIEW");
    private static final Set<String> RESOLUTIONS = Set.of("REPAIR", "REPLACEMENT", "REFUND", "REJECTION");

    private final EntityManager em;
    private final PaymentInternalClient paymentClient;
    private final NotificationService notificationService;

    public WarrantyRepository(EntityManager em, PaymentInternalClient paymentClient,
                           NotificationService notificationService) {
        this.em = em;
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
        Integer current = singleInt("SELECT COALESCE(MAX(version), 0) FROM warranty_policies WHERE category_id = ?",
                request.categoryId());
        int version = (current == null ? 0 : current) + 1;
        UUID id = UUID.randomUUID();
        em.createNativeQuery("""
                INSERT INTO warranty_policies (id, category_id, version, effective_from, effective_to,
                    warranty_months, policy_text, active, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, TRUE, ?, NOW())
                """)
                .setParameter(1, id).setParameter(2, request.categoryId()).setParameter(3, version)
                .setParameter(4, from).setParameter(5, to).setParameter(6, request.warrantyMonths())
                .setParameter(7, request.policyText().trim()).setParameter(8, actorId).executeUpdate();
        return getPolicy(id);
    }

    @Transactional
    public PolicyResponse setPolicyActive(UUID actorId, UUID policyId, boolean active) {
        getPolicy(policyId);
        em.createNativeQuery("UPDATE warranty_policies SET active = ? WHERE id = ?")
                .setParameter(1, active).setParameter(2, policyId).executeUpdate();
        return getPolicy(policyId);
    }

    @Transactional(readOnly = true)
    public List<PolicyResponse> listPolicies(UUID categoryId) {
        List<Tuple> rows;
        if (categoryId != null) {
            rows = queryTuples("SELECT * FROM warranty_policies WHERE category_id = ? ORDER BY version DESC", categoryId);
        } else {
            rows = queryTuples("SELECT * FROM warranty_policies ORDER BY category_id, version DESC");
        }
        List<PolicyResponse> result = new ArrayList<>();
        for (Tuple t : rows) result.add(mapPolicy(t));
        return result;
    }

    @Transactional(readOnly = true)
    public PolicyResponse getPolicy(UUID id) {
        List<Tuple> rows = queryTuples("SELECT * FROM warranty_policies WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "WARRANTY_POLICY_NOT_FOUND",
                    "Warranty policy was not found.");
        }
        return mapPolicy(rows.get(0));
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
        Long existing = singleLong("SELECT COUNT(*) FROM warranty_entitlements WHERE order_item_id = ?",
                request.orderItemId());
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
        em.createNativeQuery("""
                INSERT INTO warranty_entitlements (id, order_id, order_item_id, user_id, product_id, category_id,
                    policy_id, policy_version, purchase_date, starts_at, expires_at, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW())
                """)
                .setParameter(1, id).setParameter(2, request.orderId()).setParameter(3, request.orderItemId())
                .setParameter(4, request.userId()).setParameter(5, request.productId())
                .setParameter(6, request.categoryId()).setParameter(7, policy.id())
                .setParameter(8, policy.version()).setParameter(9, purchaseDate).setParameter(10, purchaseDate)
                .setParameter(11, expiresAt).executeUpdate();
        return getEntitlement(id);
    }

    @Transactional(readOnly = true)
    public List<EntitlementResponse> listOwnEntitlements(UUID userId) {
        List<Tuple> rows = queryTuples("SELECT * FROM warranty_entitlements WHERE user_id = ? ORDER BY expires_at DESC", userId);
        List<EntitlementResponse> result = new ArrayList<>();
        for (Tuple t : rows) result.add(mapEntitlement(t));
        return result;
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
        Long open = singleLong("""
                SELECT COUNT(*) FROM warranty_claims
                WHERE entitlement_id = ? AND status NOT IN ('REJECTED', 'CLOSED', 'CANCELLED')
                """, entitlement.id());
        if (open != null && open > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "OPEN_WARRANTY_CLAIM_EXISTS",
                    "An open warranty claim already exists for this entitlement.");
        }
        UUID id = UUID.randomUUID();
        String reference = reference("RC-WAR");
        em.createNativeQuery("""
                INSERT INTO warranty_claims (id, claim_reference, entitlement_id, user_id, issue_description,
                    status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, 'SUBMITTED', NOW(), NOW())
                """)
                .setParameter(1, id).setParameter(2, reference).setParameter(3, entitlement.id())
                .setParameter(4, userId).setParameter(5, request.issueDescription().trim()).executeUpdate();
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
        Long total = singleLong("SELECT COUNT(*) FROM warranty_claims WHERE user_id = ?", userId);
        long totalElements = total == null ? 0 : total;
        List<Tuple> rows = queryTuples("SELECT * FROM warranty_claims WHERE user_id = ? ORDER BY created_at DESC LIMIT ? OFFSET ?",
                userId, safeSize, safePage * safeSize);
        List<ClaimSummary> content = new ArrayList<>();
        for (Tuple t : rows) content.add(mapSummary(t));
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
        Long total = params.length == 0 ? singleLong("SELECT COUNT(*) FROM warranty_claims")
                : singleLong("SELECT COUNT(*) FROM warranty_claims" + where, params[0]);
        long totalElements = total == null ? 0 : total;
        Object[] pageParams = params.length == 0
                ? new Object[]{safeSize, safePage * safeSize}
                : new Object[]{params[0], safeSize, safePage * safeSize};
        List<Tuple> rows = queryTuples("SELECT * FROM warranty_claims" + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                pageParams);
        List<ClaimSummary> content = new ArrayList<>();
        for (Tuple t : rows) content.add(mapSummary(t));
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
        em.createNativeQuery("""
                INSERT INTO warranty_appointments (id, claim_id, mode, scheduled_at, store_id, pickup_address,
                    status, notes, created_at)
                VALUES (?, ?, ?, ?, ?, ?, 'SCHEDULED', ?, NOW())
                """)
                .setParameter(1, appointmentId).setParameter(2, claimId).setParameter(3, mode)
                .setParameter(4, Timestamp.from(request.scheduledAt().toInstant()))
                .setParameter(5, request.storeId()).setParameter(6, blankToNull(request.pickupAddress()))
                .setParameter(7, blankToNull(request.notes())).executeUpdate();
        em.createNativeQuery("""
                UPDATE warranty_claims SET status = 'INSPECTION_SCHEDULED', updated_at = NOW()
                WHERE id = ?
                """)
                .setParameter(1, claimId).executeUpdate();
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
        em.createNativeQuery("""
                UPDATE warranty_claims SET status = 'INSPECTED', inspection_outcome = ?, inspection_notes = ?,
                    updated_at = NOW() WHERE id = ?
                """)
                .setParameter(1, outcome).setParameter(2, blankToNull(request.notes()))
                .setParameter(3, claimId).executeUpdate();
        em.createNativeQuery("""
                UPDATE warranty_appointments SET status = 'COMPLETED'
                WHERE id = (SELECT id FROM warranty_appointments WHERE claim_id = ? ORDER BY scheduled_at DESC LIMIT 1)
                  AND status = 'SCHEDULED'
                """)
                .setParameter(1, claimId).executeUpdate();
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
        em.createNativeQuery("""
                UPDATE warranty_claims SET status = ?, resolution = ?, resolution_notes = ?,
                    additional_charge_required = ?, additional_charge_amount = ?, additional_charge_status = ?,
                    refund_amount = ?, updated_at = NOW()
                WHERE id = ?
                """)
                .setParameter(1, status).setParameter(2, resolution)
                .setParameter(3, blankToNull(request.resolutionNotes()))
                .setParameter(4, additionalRequired).setParameter(5, additionalAmount)
                .setParameter(6, chargeStatus).setParameter(7, refundAmount).setParameter(8, claimId)
                .executeUpdate();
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
        em.createNativeQuery("""
                UPDATE warranty_claims SET additional_charge_status = ?, updated_at = NOW() WHERE id = ?
                """)
                .setParameter(1, target).setParameter(2, claimId).executeUpdate();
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
            em.createNativeQuery("UPDATE warranty_claims SET status = 'REFUNDED', updated_at = NOW() WHERE id = ?")
                    .setParameter(1, claimId).executeUpdate();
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
        em.createNativeQuery("""
                UPDATE warranty_claims SET cost_amount = ?, cost_notes = ?, updated_at = NOW() WHERE id = ?
                """)
                .setParameter(1, request.costAmount().setScale(2, RoundingMode.HALF_UP))
                .setParameter(2, blankToNull(request.costNotes())).setParameter(3, claimId)
                .executeUpdate();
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
            em.createNativeQuery("UPDATE warranty_claims SET status = 'CLOSED', closed_at = NOW(), updated_at = NOW() WHERE id = ?")
                    .setParameter(1, claimId).executeUpdate();
        } else if (Set.of("REPLACED", "REFUNDED", "REJECTED").contains(current.status())) {
            em.createNativeQuery("UPDATE warranty_claims SET status = 'CLOSED', closed_at = NOW(), updated_at = NOW() WHERE id = ?")
                    .setParameter(1, claimId).executeUpdate();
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
        Long totalClaims = singleLong("SELECT COUNT(*) FROM warranty_claims" + where, params.toArray());
        BigDecimal totalCost = singleBigDecimal("SELECT COALESCE(SUM(cost_amount), 0) FROM warranty_claims" + where, params.toArray());
        String sharedFilters = where.toString().replaceFirst(" WHERE ", " AND ");
        BigDecimal additionalChargesRecovered = singleBigDecimal("""
                SELECT COALESCE(SUM(additional_charge_amount), 0) FROM warranty_claims
                WHERE additional_charge_status = 'PAID'
                """ + sharedFilters, params.toArray());
        BigDecimal refunds = singleBigDecimal("""
                SELECT COALESCE(SUM(refund_amount), 0) FROM warranty_claims
                WHERE resolution = 'REFUND' AND status IN ('REFUNDED', 'CLOSED')
                """ + sharedFilters, params.toArray());
        List<Tuple> byResRows = queryTuples("""
                SELECT COALESCE(resolution, 'PENDING') AS resolution, COUNT(*) AS claim_count,
                       COALESCE(SUM(cost_amount), 0) AS cost_amount, COALESCE(SUM(refund_amount), 0) AS refund_amount
                FROM warranty_claims
                """ + where + " GROUP BY COALESCE(resolution, 'PENDING') ORDER BY resolution", params.toArray());
        List<Map<String, Object>> byResolution = new ArrayList<>();
        for (Tuple t : byResRows) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("resolution", t.get("resolution", String.class));
            row.put("claimCount", ((Number) t.get("claim_count")).longValue());
            row.put("costAmount", t.get("cost_amount", BigDecimal.class));
            row.put("refundAmount", t.get("refund_amount", BigDecimal.class));
            byResolution.add(row);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totalClaims", totalClaims == null ? 0 : totalClaims);
        result.put("warrantyCostTotal", totalCost == null ? BigDecimal.ZERO : totalCost);
        result.put("additionalChargesRecovered", additionalChargesRecovered == null ? BigDecimal.ZERO : additionalChargesRecovered);
        result.put("warrantyRefundTotal", refunds == null ? BigDecimal.ZERO : refunds);
        result.put("byResolution", byResolution);
        return result;
    }

    private ClaimDetail getClaim(UUID claimId, UUID ownerFilter) {
        List<Tuple> rows = queryTuples("SELECT * FROM warranty_claims WHERE id = ?", claimId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "WARRANTY_CLAIM_NOT_FOUND", "Warranty claim was not found.");
        }
        Tuple t = rows.get(0);
        ClaimDetail detail = mapDetail(t);
        if (ownerFilter != null && !detail.userId().equals(ownerFilter)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "WARRANTY_CLAIM_NOT_FOUND", "Warranty claim was not found.");
        }
        List<Tuple> eventRows = queryTuples("SELECT * FROM warranty_claim_events WHERE claim_id = ? ORDER BY occurred_at ASC", claimId);
        List<Map<String, Object>> events = new ArrayList<>();
        for (Tuple er : eventRows) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("eventType", er.get("event_type", String.class));
            row.put("notes", er.get("notes", String.class));
            row.put("actorId", er.get("actor_id", UUID.class));
            row.put("actorRole", er.get("actor_role", String.class));
            row.put("occurredAt", toInstant(er.get("occurred_at")));
            events.add(row);
        }
        List<Tuple> apptRows = queryTuples("SELECT * FROM warranty_appointments WHERE claim_id = ? ORDER BY scheduled_at DESC", claimId);
        List<Map<String, Object>> appointments = new ArrayList<>();
        for (Tuple ar : apptRows) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", ar.get("id", UUID.class));
            row.put("mode", ar.get("mode", String.class));
            row.put("scheduledAt", toInstant(ar.get("scheduled_at")));
            row.put("storeId", ar.get("store_id", UUID.class));
            row.put("pickupAddress", ar.get("pickup_address", String.class));
            row.put("status", ar.get("status", String.class));
            row.put("notes", ar.get("notes", String.class));
            appointments.add(row);
        }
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
        List<Tuple> rows = queryTuples("SELECT * FROM warranty_entitlements WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ENTITLEMENT_NOT_FOUND",
                    "Warranty entitlement was not found.");
        }
        return mapEntitlement(rows.get(0));
    }

    private PolicyRow findPolicy(UUID categoryId, LocalDate date) {
        List<Tuple> rows = queryTuples("""
                SELECT * FROM warranty_policies
                WHERE category_id = ? AND active = TRUE AND effective_from <= ?
                  AND (effective_to IS NULL OR effective_to >= ?)
                ORDER BY effective_from DESC, version DESC LIMIT 1
                """, categoryId, date, date);
        return rows.isEmpty() ? null : mapPolicyRow(rows.get(0));
    }

    private void event(UUID claimId, String type, UUID actorId, String role, String notes) {
        em.createNativeQuery("""
                INSERT INTO warranty_claim_events (id, claim_id, event_type, notes, actor_id, actor_role, occurred_at)
                VALUES (?, ?, ?, ?, ?, ?, NOW())
                """)
                .setParameter(1, UUID.randomUUID()).setParameter(2, claimId).setParameter(3, type)
                .setParameter(4, notes).setParameter(5, actorId).setParameter(6, role).executeUpdate();
    }

    private PolicyRow mapPolicyRow(Tuple t) {
        Object ef = t.get("effective_from");
        Object et = t.get("effective_to");
        LocalDate effFrom = ef instanceof LocalDate ld ? ld : ef instanceof java.sql.Date sd ? sd.toLocalDate() : null;
        LocalDate effTo = et instanceof LocalDate ld ? ld : et instanceof java.sql.Date sd ? sd.toLocalDate() : null;
        return new PolicyRow(t.get("id", UUID.class), t.get("category_id", UUID.class),
                ((Number) t.get("version")).intValue(), effFrom, effTo,
                ((Number) t.get("warranty_months")).intValue(), t.get("policy_text", String.class),
                Boolean.TRUE.equals(t.get("active")), t.get("created_by", UUID.class),
                toInstant(t.get("created_at")));
    }

    private PolicyResponse mapPolicy(Tuple t) {
        return toPolicyResponse(mapPolicyRow(t));
    }

    private PolicyResponse toPolicyResponse(PolicyRow row) {
        return new PolicyResponse(row.id(), row.categoryId(), row.version(), row.effectiveFrom(),
                row.effectiveTo(), row.warrantyMonths(), row.policyText(), row.active(),
                row.createdBy(), row.createdAt());
    }

    private EntitlementResponse mapEntitlement(Tuple t) {
        Object pd = t.get("purchase_date");
        Object st = t.get("starts_at");
        Object ex = t.get("expires_at");
        LocalDate purchase = pd instanceof LocalDate ld ? ld : pd instanceof java.sql.Date sd ? sd.toLocalDate() : null;
        LocalDate starts = st instanceof LocalDate ld ? ld : st instanceof java.sql.Date sd ? sd.toLocalDate() : null;
        LocalDate expires = ex instanceof LocalDate ld ? ld : ex instanceof java.sql.Date sd ? sd.toLocalDate() : null;
        return new EntitlementResponse(t.get("id", UUID.class), t.get("order_id", UUID.class),
                t.get("order_item_id", UUID.class), t.get("user_id", UUID.class),
                t.get("product_id", UUID.class), t.get("category_id", UUID.class),
                t.get("policy_id", UUID.class), ((Number) t.get("policy_version")).intValue(),
                purchase, starts, expires, toInstant(t.get("created_at")));
    }

    private ClaimSummary mapSummary(Tuple t) {
        return new ClaimSummary(t.get("id", UUID.class), t.get("claim_reference", String.class),
                t.get("entitlement_id", UUID.class), t.get("user_id", UUID.class),
                t.get("issue_description", String.class), t.get("status", String.class),
                t.get("resolution", String.class), t.get("refund_amount", BigDecimal.class),
                t.get("cost_amount", BigDecimal.class), toInstant(t.get("created_at")),
                toInstant(t.get("updated_at")));
    }

    private ClaimDetail mapDetail(Tuple t) {
        Object pv = null;
        // ClaimDetail doesn't need policy version
        return new ClaimDetail(t.get("id", UUID.class), t.get("claim_reference", String.class),
                t.get("entitlement_id", UUID.class), t.get("user_id", UUID.class),
                t.get("issue_description", String.class), t.get("status", String.class),
                t.get("resolution", String.class), t.get("resolution_notes", String.class),
                t.get("inspection_outcome", String.class), t.get("inspection_notes", String.class),
                Boolean.TRUE.equals(t.get("additional_charge_required")),
                t.get("additional_charge_amount", BigDecimal.class),
                t.get("additional_charge_status", String.class), t.get("refund_amount", BigDecimal.class),
                t.get("cost_amount", BigDecimal.class), t.get("cost_notes", String.class),
                toInstant(t.get("created_at")), toInstant(t.get("updated_at")),
                toInstant(t.get("closed_at")), List.of(), List.of());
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

    private Instant toInstant(Object value) {
        if (value == null) return null;
        if (value instanceof Instant i) return i;
        if (value instanceof Timestamp ts) return ts.toInstant();
        if (value instanceof OffsetDateTime odt) return odt.toInstant();
        if (value instanceof java.sql.Date sd) {
            return sd.toLocalDate().atStartOfDay(java.time.ZoneOffset.UTC).toInstant();
        }
        try {
            return OffsetDateTime.parse(String.valueOf(value)).toInstant();
        } catch (RuntimeException ex) {
            try {
                return Instant.parse(String.valueOf(value));
            } catch (RuntimeException ignored) {
                return null;
            }
        }
    }

    private int singleInt(String sql, Object... params) {
        Query q = em.createNativeQuery(sql);
        for (int i = 0; i < params.length; i++) q.setParameter(i + 1, params[i]);
        Object c = q.getSingleResult();
        return c == null ? 0 : ((Number) c).intValue();
    }

    private long singleLong(String sql, Object... params) {
        Query q = em.createNativeQuery(sql);
        for (int i = 0; i < params.length; i++) q.setParameter(i + 1, params[i]);
        Object c = q.getSingleResult();
        return c == null ? 0L : ((Number) c).longValue();
    }

    private BigDecimal singleBigDecimal(String sql, Object... params) {
        Query q = em.createNativeQuery(sql);
        for (int i = 0; i < params.length; i++) q.setParameter(i + 1, params[i]);
        Object c = q.getSingleResult();
        if (c == null) return BigDecimal.ZERO;
        if (c instanceof BigDecimal bd) return bd;
        return new BigDecimal(String.valueOf(c));
    }

    @SuppressWarnings("unchecked")
    private List<Tuple> queryTuples(String sql, Object... params) {
        Query q = em.createNativeQuery(sql, Tuple.class);
        for (int i = 0; i < params.length; i++) q.setParameter(i + 1, params[i]);
        return q.getResultList();
    }

    private record PolicyRow(UUID id, UUID categoryId, int version, LocalDate effectiveFrom, LocalDate effectiveTo,
                             int warrantyMonths, String policyText, boolean active, UUID createdBy, Instant createdAt) {
    }
}
