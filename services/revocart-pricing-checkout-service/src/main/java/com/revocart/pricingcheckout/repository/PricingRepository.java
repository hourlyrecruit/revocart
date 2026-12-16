package com.revocart.pricingcheckout.repository;

import com.revocart.pricingcheckout.dto.request.CouponRequest;
import com.revocart.pricingcheckout.dto.request.GstRegistrationRequest;
import com.revocart.pricingcheckout.dto.request.PromotionRequest;
import com.revocart.pricingcheckout.dto.request.ShippingRateRequest;
import com.revocart.pricingcheckout.dto.request.ShippingZoneRequest;
import com.revocart.pricingcheckout.dto.request.TaxConfigurationRequest;
import com.revocart.pricingcheckout.dto.response.CouponRedemptionResponse;
import com.revocart.pricingcheckout.dto.response.CouponResponse;
import com.revocart.pricingcheckout.dto.response.GstRegistrationResponse;
import com.revocart.pricingcheckout.dto.response.PromotionResponse;
import com.revocart.pricingcheckout.dto.response.ShippingRateResponse;
import com.revocart.pricingcheckout.dto.response.ShippingZoneResponse;
import com.revocart.pricingcheckout.dto.response.TaxConfigurationResponse;
import com.revocart.pricingcheckout.exception.ApiException;
import com.revocart.pricingcheckout.mapper.PricingMapper;
import com.revocart.pricingcheckout.service.PricingService;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Repository
public class PricingRepository {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final Set<String> DISCOUNT_TYPES = Set.of("PERCENT", "FIXED");
    private static final Set<String> SUBSIDY_TYPES = Set.of("NONE", "PARTIAL", "FULL");
    private static final Set<String> RATE_TYPES = Set.of("FIXED", "COURIER");

    private final JdbcTemplate jdbc;

    public PricingRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public TaxConfigurationResponse saveTaxConfiguration(UUID actorId, TaxConfigurationRequest request) {
        if (request == null || request.hsnSac() == null || request.hsnSac().isBlank()
                || request.gstRate() == null || request.gstRate().compareTo(BigDecimal.ZERO) < 0
                || request.gstRate().compareTo(HUNDRED) > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "HSN/SAC and a GST rate between 0 and 100 are required.");
        }
        if ((request.categoryId() == null && request.productId() == null)
                || (request.categoryId() != null && request.productId() != null)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Set exactly one of categoryId or productId.");
        }
        UUID existingId = null;
        if (request.categoryId() != null) {
            List<UUID> ids = jdbc.query("SELECT id FROM tax_configurations WHERE category_id = ?",
                    (rs, n) -> rs.getObject("id", UUID.class), request.categoryId());
            existingId = ids.isEmpty() ? null : ids.get(0);
        } else {
            List<UUID> ids = jdbc.query("SELECT id FROM tax_configurations WHERE product_id = ?",
                    (rs, n) -> rs.getObject("id", UUID.class), request.productId());
            existingId = ids.isEmpty() ? null : ids.get(0);
        }
        if (existingId == null) {
            UUID id = UUID.randomUUID();
            jdbc.update("""
                    INSERT INTO tax_configurations (id, category_id, product_id, hsn_sac, gst_rate, active,
                        created_by, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, TRUE, ?, NOW(), NOW())
                    """, id, request.categoryId(), request.productId(), request.hsnSac().trim(),
                    request.gstRate(), actorId);
            return getTaxConfiguration(id);
        }
        jdbc.update("""
                UPDATE tax_configurations SET hsn_sac = ?, gst_rate = ?, active = TRUE, updated_at = NOW()
                WHERE id = ?
                """, request.hsnSac().trim(), request.gstRate(), existingId);
        return getTaxConfiguration(existingId);
    }

    @Transactional(readOnly = true)
    public List<TaxConfigurationResponse> listTaxConfigurations() {
        return jdbc.query("SELECT * FROM tax_configurations ORDER BY created_at DESC",
                (rs, n) -> PricingMapper.mapTax(rs));
    }

    @Transactional(readOnly = true)
    public TaxConfigurationResponse getTaxConfiguration(UUID id) {
        List<TaxConfigurationResponse> rows = jdbc.query("SELECT * FROM tax_configurations WHERE id = ?",
                (rs, n) -> PricingMapper.mapTax(rs), id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "TAX_CONFIGURATION_NOT_FOUND",
                    "Tax configuration was not found.");
        }
        return rows.get(0);
    }

    @Transactional
    public TaxConfigurationResponse setTaxActive(UUID id, boolean active) {
        getTaxConfiguration(id);
        jdbc.update("UPDATE tax_configurations SET active = ?, updated_at = NOW() WHERE id = ?", active, id);
        return getTaxConfiguration(id);
    }

    @Transactional
    public GstRegistrationResponse saveGstRegistration(UUID actorId, GstRegistrationRequest request) {
        if (request == null || isBlank(request.legalBusinessName()) || isBlank(request.businessAddress())
                || isBlank(request.gstin()) || isBlank(request.state())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Legal business name, address, GSTIN and state are required.");
        }
        List<UUID> existing = jdbc.query("SELECT id FROM gst_registration WHERE active = TRUE LIMIT 1",
                (rs, n) -> rs.getObject("id", UUID.class));
        UUID id = existing.isEmpty() ? UUID.randomUUID() : existing.get(0);
        if (existing.isEmpty()) {
            jdbc.update("""
                    INSERT INTO gst_registration (id, legal_business_name, business_address, gstin, state,
                        state_code, invoice_series_prefix, active, updated_by, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, TRUE, ?, NOW())
                    """, id, request.legalBusinessName().trim(), request.businessAddress().trim(),
                    request.gstin().trim().toUpperCase(Locale.ROOT), request.state().trim(),
                    blankToNull(request.stateCode()),
                    isBlank(request.invoiceSeriesPrefix()) ? "RC-INV" : request.invoiceSeriesPrefix().trim(),
                    actorId);
        } else {
            jdbc.update("""
                    UPDATE gst_registration SET legal_business_name = ?, business_address = ?, gstin = ?,
                        state = ?, state_code = ?, invoice_series_prefix = ?, updated_by = ?, updated_at = NOW()
                    WHERE id = ?
                    """, request.legalBusinessName().trim(), request.businessAddress().trim(),
                    request.gstin().trim().toUpperCase(Locale.ROOT), request.state().trim(),
                    blankToNull(request.stateCode()),
                    isBlank(request.invoiceSeriesPrefix()) ? "RC-INV" : request.invoiceSeriesPrefix().trim(),
                    actorId, id);
        }
        return getGstRegistration();
    }

    @Transactional(readOnly = true)
    public GstRegistrationResponse getGstRegistration() {
        List<GstRegistrationResponse> rows = jdbc.query(
                "SELECT * FROM gst_registration WHERE active = TRUE ORDER BY updated_at DESC LIMIT 1",
                (rs, n) -> PricingMapper.mapGstRegistration(rs));
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "GST_CONFIGURATION_NOT_FOUND",
                    "GST registration details are not configured.");
        }
        return rows.get(0);
    }

    @Transactional
    public CouponResponse createCoupon(UUID actorId, CouponRequest request) {
        validateCouponRequest(request);
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        Long exists = jdbc.queryForObject("SELECT COUNT(*) FROM coupons WHERE code = ?", Long.class, code);
        if (exists != null && exists > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "COUPON_CODE_EXISTS", "Coupon code already exists.");
        }
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO coupons (id, code, description, discount_type, discount_value, min_order_amount,
                    max_discount_amount, applicable_product_id, applicable_category_id, starts_at, ends_at,
                    usage_limit, per_user_limit, active, created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, TRUE, ?, NOW(), NOW())
                """, id, code, blankToNull(request.description()),
                request.discountType().trim().toUpperCase(Locale.ROOT), request.discountValue(),
                request.minOrderAmount() == null ? BigDecimal.ZERO : request.minOrderAmount(),
                request.maxDiscountAmount(), request.applicableProductId(), request.applicableCategoryId(),
                Timestamp.from(parseInstant(request.startsAt())), Timestamp.from(parseInstant(request.endsAt())),
                request.usageLimit(), request.perUserLimit() == null ? 1 : request.perUserLimit(), actorId);
        return getCoupon(id);
    }

    @Transactional
    public CouponResponse setCouponActive(UUID id, boolean active) {
        getCoupon(id);
        jdbc.update("UPDATE coupons SET active = ?, updated_at = NOW() WHERE id = ?", active, id);
        return getCoupon(id);
    }

    @Transactional(readOnly = true)
    public List<CouponResponse> listCoupons() {
        return jdbc.query("SELECT * FROM coupons ORDER BY created_at DESC", (rs, n) -> PricingMapper.mapCoupon(rs));
    }

    @Transactional(readOnly = true)
    public CouponResponse getCoupon(UUID id) {
        List<CouponResponse> rows = jdbc.query("SELECT * FROM coupons WHERE id = ?",
                (rs, n) -> PricingMapper.mapCoupon(rs), id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "COUPON_NOT_FOUND", "Coupon was not found.");
        }
        return rows.get(0);
    }

    @Transactional
    public PromotionResponse createPromotion(UUID actorId, PromotionRequest request) {
        validatePromotion(request);
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO promotion_rules (id, name, applicable_product_id, applicable_category_id,
                    discount_type, discount_value, min_quantity, max_discount_amount, starts_at, ends_at,
                    priority, active, created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, TRUE, ?, NOW(), NOW())
                """, id, request.name().trim(), request.applicableProductId(), request.applicableCategoryId(),
                request.discountType().trim().toUpperCase(Locale.ROOT), request.discountValue(),
                request.minQuantity() == null ? 1 : request.minQuantity(), request.maxDiscountAmount(),
                Timestamp.from(parseInstant(request.startsAt())), Timestamp.from(parseInstant(request.endsAt())),
                request.priority() == null ? 0 : request.priority(), actorId);
        return getPromotion(id);
    }

    @Transactional
    public PromotionResponse setPromotionActive(UUID id, boolean active) {
        getPromotion(id);
        jdbc.update("UPDATE promotion_rules SET active = ?, updated_at = NOW() WHERE id = ?", active, id);
        return getPromotion(id);
    }

    @Transactional(readOnly = true)
    public List<PromotionResponse> listPromotions() {
        return jdbc.query("SELECT * FROM promotion_rules ORDER BY priority DESC, created_at DESC",
                (rs, n) -> PricingMapper.mapPromotion(rs));
    }

    @Transactional(readOnly = true)
    public PromotionResponse getPromotion(UUID id) {
        List<PromotionResponse> rows = jdbc.query("SELECT * FROM promotion_rules WHERE id = ?",
                (rs, n) -> PricingMapper.mapPromotion(rs), id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PROMOTION_NOT_FOUND", "Promotion rule was not found.");
        }
        return rows.get(0);
    }

    @Transactional
    public ShippingZoneResponse createShippingZone(ShippingZoneRequest request) {
        if (request == null || isBlank(request.name())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Zone name is required.");
        }
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO shipping_zones (id, name, country, state, city, pincode_prefix, active, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, TRUE, NOW(), NOW())
                """, id, request.name().trim(),
                isBlank(request.country()) ? "India" : request.country().trim(),
                blankToNull(request.state()), blankToNull(request.city()), blankToNull(request.pincodePrefix()));
        return getShippingZone(id);
    }

    @Transactional(readOnly = true)
    public List<ShippingZoneResponse> listShippingZones() {
        return jdbc.query("SELECT * FROM shipping_zones ORDER BY name", (rs, n) -> PricingMapper.mapZone(rs));
    }

    @Transactional(readOnly = true)
    public ShippingZoneResponse getShippingZone(UUID id) {
        List<ShippingZoneResponse> rows = jdbc.query("SELECT * FROM shipping_zones WHERE id = ?",
                (rs, n) -> PricingMapper.mapZone(rs), id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "SHIPPING_ZONE_NOT_FOUND", "Shipping zone was not found.");
        }
        return rows.get(0);
    }

    @Transactional
    public ShippingRateResponse createShippingRate(ShippingRateRequest request) {
        getShippingZone(request.zoneId());
        if (request.baseRate() == null || request.baseRate().compareTo(BigDecimal.ZERO) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "A non-negative base rate is required.");
        }
        String rateType = request.rateType() == null ? "FIXED" : request.rateType().trim().toUpperCase(Locale.ROOT);
        String subsidy = request.subsidyType() == null ? "NONE" : request.subsidyType().trim().toUpperCase(Locale.ROOT);
        if (!RATE_TYPES.contains(rateType) || !SUBSIDY_TYPES.contains(subsidy)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Invalid shipping rate type or subsidy type.");
        }
        if ("COURIER".equals(rateType) && isBlank(request.courierProvider())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Courier provider is required for courier rates.");
        }
        int minDays = request.etaMinDays() == null ? 1 : request.etaMinDays();
        int maxDays = request.etaMaxDays() == null ? Math.max(1, minDays) : request.etaMaxDays();
        if (minDays < 0 || maxDays < minDays) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Invalid ETA day range.");
        }
        BigDecimal subsidyValue = request.subsidyValue() == null ? BigDecimal.ZERO : request.subsidyValue();
        if ("FULL".equals(subsidy)) {
            subsidyValue = BigDecimal.ZERO;
        } else if (subsidyValue.compareTo(BigDecimal.ZERO) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Subsidy value cannot be negative.");
        }
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO shipping_rates (id, zone_id, rate_type, courier_provider, base_rate,
                    free_shipping_threshold, subsidy_type, subsidy_value, eta_min_days, eta_max_days,
                    active, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, TRUE, NOW(), NOW())
                """, id, request.zoneId(), rateType, blankToNull(request.courierProvider()),
                request.baseRate(), request.freeShippingThreshold(), subsidy, subsidyValue, minDays, maxDays);
        return getShippingRate(id);
    }

    @Transactional(readOnly = true)
    public List<ShippingRateResponse> listShippingRates(UUID zoneId) {
        if (zoneId != null) {
            return jdbc.query("SELECT * FROM shipping_rates WHERE zone_id = ? ORDER BY base_rate",
                    (rs, n) -> PricingMapper.mapRate(rs), zoneId);
        }
        return jdbc.query("SELECT * FROM shipping_rates ORDER BY zone_id, base_rate", (rs, n) -> PricingMapper.mapRate(rs));
    }

    @Transactional(readOnly = true)
    public ShippingRateResponse getShippingRate(UUID id) {
        List<ShippingRateResponse> rows = jdbc.query("SELECT * FROM shipping_rates WHERE id = ?",
                (rs, n) -> PricingMapper.mapRate(rs), id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "SHIPPING_RATE_NOT_FOUND", "Shipping rate was not found.");
        }
        return rows.get(0);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> quoteShipping(String pincode, String city, String state, BigDecimal subtotal) {
        return shippingQuote(pincode, city, state, subtotal == null ? BigDecimal.ZERO : subtotal);
    }

    // Pricing core (preserved)
    public PricingService.PricingResult price(List<PricingService.LineInput> lines, String couponCode, UUID userId,
                               String fulfillmentMode, String state, String city, String pincode) {
        if (lines == null || lines.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CART_EMPTY", "Your cart is empty.");
        }
        LocalDateNow now = new LocalDateNow();
        List<PricingService.PricedLine> pricedLines = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal lineDiscountTotal = BigDecimal.ZERO;
        BigDecimal taxableBase = BigDecimal.ZERO;
        BigDecimal totalTax = BigDecimal.ZERO;
        BigDecimal totalCgst = BigDecimal.ZERO;
        BigDecimal totalSgst = BigDecimal.ZERO;
        BigDecimal totalIgst = BigDecimal.ZERO;
        GstRegistrationResponse gst = null;
        boolean delivery = !"PICKUP".equalsIgnoreCase(fulfillmentMode);
        if (delivery) {
            gst = findGstRegistration();
        } else {
            gst = findGstRegistrationOrNull();
        }
        for (PricingService.LineInput line : lines) {
            BigDecimal base = line.unitPrice().multiply(BigDecimal.valueOf(line.quantity()))
                    .setScale(2, RoundingMode.HALF_UP);
            subtotal = subtotal.add(base);
            BigDecimal promotionDiscount = bestPromotionDiscount(line.productId(), line.categoryId(),
                    line.quantity(), base, now.instant());
            BigDecimal afterPromotion = base.subtract(promotionDiscount).max(BigDecimal.ZERO);
            PricingService.TaxRate taxRate = findTaxRate(line.productId(), line.categoryId());
            if (taxRate == null) {
                throw new ApiException(HttpStatus.CONFLICT, "TAX_CONFIGURATION_NOT_FOUND",
                        "No GST configuration exists for product " + line.productId() + ".");
            }
            pricedLines.add(new PricingService.PricedLine(line, base, promotionDiscount, BigDecimal.ZERO, taxRate,
                    afterPromotion));
            lineDiscountTotal = lineDiscountTotal.add(promotionDiscount);
        }
        subtotal = subtotal.setScale(2, RoundingMode.HALF_UP);

        BigDecimal couponDiscount = BigDecimal.ZERO;
        PricingService.CouponRow coupon = null;
        if (!isBlank(couponCode)) {
            coupon = validateCouponInternal(couponCode, userId, subtotal, pricedLines, now.instant());
            BigDecimal eligibleBase = BigDecimal.ZERO;
            for (PricingService.PricedLine pl : pricedLines) {
                if (couponApplies(coupon, pl.input().productId(), pl.input().categoryId())) {
                    eligibleBase = eligibleBase.add(pl.afterPromotion());
                }
            }
            if ("PERCENT".equals(coupon.discountType())) {
                couponDiscount = eligibleBase.multiply(coupon.discountValue()).divide(HUNDRED, 2, RoundingMode.HALF_UP);
            } else {
                couponDiscount = coupon.discountValue();
            }
            if (coupon.maxDiscountAmount() != null && couponDiscount.compareTo(coupon.maxDiscountAmount()) > 0) {
                couponDiscount = coupon.maxDiscountAmount();
            }
            couponDiscount = couponDiscount.min(eligibleBase).setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal eligibleTotal = BigDecimal.ZERO;
        for (PricingService.PricedLine pl : pricedLines) {
            if (coupon == null || couponApplies(coupon, pl.input().productId(), pl.input().categoryId())) {
                eligibleTotal = eligibleTotal.add(pl.afterPromotion());
            }
        }
        List<PricingService.PricedLine> finalLines = new ArrayList<>();
        BigDecimal allocatedCoupon = BigDecimal.ZERO;
        for (int i = 0; i < pricedLines.size(); i++) {
            PricingService.PricedLine pl = pricedLines.get(i);
            BigDecimal share = BigDecimal.ZERO;
            boolean eligible = coupon == null || couponApplies(coupon, pl.input().productId(), pl.input().categoryId());
            if (coupon != null && eligible && eligibleTotal.compareTo(BigDecimal.ZERO) > 0) {
                if (i == pricedLines.size() - 1) {
                    share = couponDiscount.subtract(allocatedCoupon);
                } else {
                    share = couponDiscount.multiply(pl.afterPromotion())
                            .divide(eligibleTotal, 2, RoundingMode.HALF_UP);
                    allocatedCoupon = allocatedCoupon.add(share);
                }
            }
            BigDecimal taxable = pl.afterPromotion().subtract(share).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            BigDecimal tax = taxable.multiply(BigDecimal.valueOf(pl.taxRate().gstRate()))
                    .divide(HUNDRED, 2, RoundingMode.HALF_UP);
            BigDecimal cgst = BigDecimal.ZERO;
            BigDecimal sgst = BigDecimal.ZERO;
            BigDecimal igst = BigDecimal.ZERO;
            boolean intraState = isIntraState(gst, state);
            if (intraState) {
                cgst = tax.divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);
                sgst = tax.subtract(cgst);
            } else {
                igst = tax;
            }
            taxableBase = taxableBase.add(taxable);
            totalTax = totalTax.add(tax);
            totalCgst = totalCgst.add(cgst);
            totalSgst = totalSgst.add(sgst);
            totalIgst = totalIgst.add(igst);
            finalLines.add(new PricingService.PricedLine(pl.input(), pl.baseAmount(), pl.promotionDiscount(),
                    share.setScale(2, RoundingMode.HALF_UP), pl.taxRate(), taxable, cgst, sgst, igst, tax));
        }
        BigDecimal totalDiscount = lineDiscountTotal.add(couponDiscount).setScale(2, RoundingMode.HALF_UP);

        BigDecimal shippingFee = BigDecimal.ZERO;
        PricingService.ShippingQuote shippingQuote = null;
        if (delivery) {
            Map<String, Object> quote = shippingQuote(pincode, city, state, subtotal.subtract(totalDiscount));
            shippingQuote = new PricingService.ShippingQuote((String) quote.get("zoneName"), (String) quote.get("rateType"),
                    (String) quote.get("courierProvider"), (BigDecimal) quote.get("shippingFee"),
                    (Integer) quote.get("etaMinDays"), (Integer) quote.get("etaMaxDays"));
            shippingFee = shippingQuote.shippingFee();
        }
        BigDecimal payable = subtotal.subtract(totalDiscount).add(totalTax).add(shippingFee)
                .setScale(2, RoundingMode.HALF_UP);
        return new PricingService.PricingResult(finalLines, subtotal, totalDiscount, couponDiscount, totalTax, totalCgst,
                totalSgst, totalIgst, shippingFee, payable, coupon == null ? null : coupon.id(),
                coupon == null ? null : coupon.code(), shippingQuote, gst);
    }

    // coupon/promotion/shipping internals (preserved)
    public CouponRedemptionResponse reserveCoupon(UUID couponId, UUID userId, String checkoutReference,
                                                  BigDecimal discountAmount) {
        if (couponId == null) {
            return null;
        }
        jdbc.update("""
                INSERT INTO coupon_redemptions (id, coupon_id, user_id, checkout_reference, discount_amount,
                    status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, 'RESERVED', NOW(), NOW())
                ON CONFLICT (checkout_reference) DO NOTHING
                """, UUID.randomUUID(), couponId, userId, checkoutReference, discountAmount);
        List<CouponRedemptionResponse> rows = jdbc.query(
                "SELECT * FROM coupon_redemptions WHERE checkout_reference = ?",
                (rs, n) -> PricingMapper.mapCouponRedemption(rs, checkoutReference), checkoutReference);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public void confirmCoupon(String checkoutReference, UUID orderId) {
        jdbc.update("""
                UPDATE coupon_redemptions SET status = 'CONFIRMED', order_id = ?, updated_at = NOW()
                WHERE checkout_reference = ? AND status = 'RESERVED'
                """, orderId, checkoutReference);
    }

    public void cancelCoupon(String checkoutReference) {
        jdbc.update("""
                UPDATE coupon_redemptions SET status = 'CANCELLED', updated_at = NOW()
                WHERE checkout_reference = ? AND status = 'RESERVED'
                """, checkoutReference);
    }

    // private helpers
    private BigDecimal bestPromotionDiscount(UUID productId, UUID categoryId, int quantity, BigDecimal base, Instant now) {
        List<PricingService.PromotionRow> promotions = jdbc.query("""
                SELECT * FROM promotion_rules
                WHERE active = TRUE AND starts_at <= ? AND ends_at >= ?
                  AND min_quantity <= ?
                  AND ((applicable_product_id = ?) OR (applicable_category_id = ?))
                ORDER BY priority DESC
                """, (rs, n) -> PricingMapper.mapPromotionRow(rs), Timestamp.from(now), Timestamp.from(now), quantity,
                productId, categoryId == null ? new UUID(0, 0) : categoryId);
        BigDecimal best = BigDecimal.ZERO;
        for (PricingService.PromotionRow promo : promotions) {
            BigDecimal discount = "PERCENT".equals(promo.discountType())
                    ? base.multiply(promo.discountValue()).divide(HUNDRED, 2, RoundingMode.HALF_UP)
                    : promo.discountValue();
            if (promo.maxDiscountAmount() != null && discount.compareTo(promo.maxDiscountAmount()) > 0) {
                discount = promo.maxDiscountAmount();
            }
            discount = discount.min(base);
            if (discount.compareTo(best) > 0) {
                best = discount;
            }
        }
        return best.setScale(2, RoundingMode.HALF_UP);
    }

    private PricingService.CouponRow validateCouponInternal(String code, UUID userId, BigDecimal subtotal,
                                             List<PricingService.PricedLine> lines, Instant now) {
        List<PricingService.CouponRow> rows = jdbc.query("SELECT * FROM coupons WHERE UPPER(code) = ?",
                (rs, n) -> PricingMapper.mapCouponRow(rs), code.trim().toUpperCase(Locale.ROOT));
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "COUPON_NOT_FOUND", "Coupon code was not found.");
        }
        PricingService.CouponRow coupon = rows.get(0);
        if (!coupon.active()) {
            throw new ApiException(HttpStatus.CONFLICT, "COUPON_INACTIVE", "Coupon is not active.");
        }
        if (now.isBefore(coupon.startsAt()) || now.isAfter(coupon.endsAt())) {
            throw new ApiException(HttpStatus.CONFLICT, "COUPON_NOT_ACTIVE",
                    "Coupon is not valid at this time.");
        }
        if (subtotal.compareTo(coupon.minOrderAmount()) < 0) {
            throw new ApiException(HttpStatus.CONFLICT, "COUPON_MINIMUM_NOT_MET",
                    "Coupon requires a minimum order amount of " + coupon.minOrderAmount() + ".");
        }
        boolean hasEligible = lines.stream().anyMatch(l ->
                couponApplies(coupon, l.input().productId(), l.input().categoryId()));
        if (!hasEligible) {
            throw new ApiException(HttpStatus.CONFLICT, "COUPON_NOT_APPLICABLE",
                    "Coupon is not applicable to items in your cart.");
        }
        Long userUses = jdbc.queryForObject("""
                SELECT COUNT(*) FROM coupon_redemptions
                WHERE coupon_id = ? AND user_id = ? AND status IN ('RESERVED', 'CONFIRMED')
                """, Long.class, coupon.id(), userId);
        if (userUses != null && userUses >= coupon.perUserLimit()) {
            throw new ApiException(HttpStatus.CONFLICT, "COUPON_USER_LIMIT_REACHED",
                    "Coupon usage limit for this account has been reached.");
        }
        if (coupon.usageLimit() != null) {
            Long totalUses = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM coupon_redemptions
                    WHERE coupon_id = ? AND status IN ('RESERVED', 'CONFIRMED')
                    """, Long.class, coupon.id());
            if (totalUses != null && totalUses >= coupon.usageLimit()) {
                throw new ApiException(HttpStatus.CONFLICT, "COUPON_USAGE_LIMIT_REACHED",
                        "Coupon usage limit has been reached.");
            }
        }
        return coupon;
    }

    private PricingService.TaxRate findTaxRate(UUID productId, UUID categoryId) {
        List<PricingService.TaxRate> rows = jdbc.query("""
                SELECT hsn_sac, gst_rate FROM tax_configurations
                WHERE active = TRUE AND ((product_id = ?) OR (category_id = ? AND ? IS NOT NULL))
                ORDER BY CASE WHEN product_id = ? THEN 0 ELSE 1 END LIMIT 1
                """, (rs, n) -> PricingMapper.mapTaxRate(rs),
                productId, categoryId == null ? new UUID(0, 0) : categoryId, categoryId, productId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private GstRegistrationResponse findGstRegistration() {
        GstRegistrationResponse gst = findGstRegistrationOrNull();
        if (gst == null) {
            throw new ApiException(HttpStatus.CONFLICT, "GST_CONFIGURATION_NOT_FOUND",
                    "GST registration details are not configured.");
        }
        return gst;
    }

    private GstRegistrationResponse findGstRegistrationOrNull() {
        List<GstRegistrationResponse> rows = jdbc.query(
                "SELECT * FROM gst_registration WHERE active = TRUE ORDER BY updated_at DESC LIMIT 1",
                (rs, n) -> PricingMapper.mapGstRegistration(rs));
        return rows.isEmpty() ? null : rows.get(0);
    }

    private boolean isIntraState(GstRegistrationResponse gst, String buyerState) {
        if (gst == null || isBlank(buyerState)) {
            return true;
        }
        return gst.state().trim().equalsIgnoreCase(buyerState.trim());
    }

    private boolean couponApplies(PricingService.CouponRow coupon, UUID productId, UUID categoryId) {
        if (coupon.applicableProductId() != null) {
            return coupon.applicableProductId().equals(productId);
        }
        if (coupon.applicableCategoryId() != null) {
            return coupon.applicableCategoryId().equals(categoryId);
        }
        return true;
    }

    private Map<String, Object> shippingQuote(String pincode, String city, String state, BigDecimal discountedSubtotal) {
        List<PricingService.ZoneRow> zones = jdbc.query("""
                SELECT * FROM shipping_zones WHERE active = TRUE ORDER BY
                    CASE WHEN pincode_prefix IS NOT NULL THEN 0 WHEN city IS NOT NULL THEN 1 WHEN state IS NOT NULL THEN 2 ELSE 3 END
                """, (rs, n) -> PricingMapper.mapZoneRow(rs));
        List<PricingService.ZoneRow> matches = new ArrayList<>();
        for (PricingService.ZoneRow zone : zones) {
            boolean matchesZone = true;
            if (zone.pincodePrefix() != null) {
                matchesZone = !isBlank(pincode) && pincode.trim().startsWith(zone.pincodePrefix());
            }
            if (matchesZone && zone.city() != null) {
                matchesZone = !isBlank(city) && zone.city().equalsIgnoreCase(city.trim());
            }
            if (matchesZone && zone.state() != null) {
                matchesZone = !isBlank(state) && zone.state().equalsIgnoreCase(state.trim());
            }
            if (matchesZone) {
                matches.add(zone);
            }
        }
        if (zones.isEmpty()) {
            BigDecimal flat = new BigDecimal("0.00");
            Map<String, Object> fallback = new LinkedHashMap<>();
            fallback.put("serviceable", true);
            fallback.put("zoneName", null);
            fallback.put("rateType", "FLAT");
            fallback.put("courierProvider", null);
            fallback.put("shippingFee", flat);
            fallback.put("etaMinDays", 1);
            fallback.put("etaMaxDays", 5);
            fallback.put("options", List.of(fallback));
            return fallback;
        }
        List<Map<String, Object>> options = new ArrayList<>();
        for (PricingService.ZoneRow zone : matches) {
            List<PricingService.RateRow> rates = jdbc.query(
                    "SELECT * FROM shipping_rates WHERE zone_id = ? AND active = TRUE ORDER BY base_rate",
                    (rs, n) -> PricingMapper.mapRateRow(rs), zone.id());
            for (PricingService.RateRow rate : rates) {
                BigDecimal fee = rate.baseRate();
                if (rate.freeShippingThreshold() != null
                        && discountedSubtotal.compareTo(rate.freeShippingThreshold()) >= 0) {
                    fee = BigDecimal.ZERO;
                } else if ("FULL".equals(rate.subsidyType())) {
                    fee = BigDecimal.ZERO;
                } else if ("PARTIAL".equals(rate.subsidyType())) {
                    fee = fee.subtract(rate.subsidyValue()).max(BigDecimal.ZERO);
                }
                Map<String, Object> option = new LinkedHashMap<>();
                option.put("serviceable", true);
                option.put("zoneId", zone.id());
                option.put("zoneName", zone.name());
                option.put("rateType", rate.rateType());
                option.put("courierProvider", rate.courierProvider());
                option.put("shippingFee", fee.setScale(2, RoundingMode.HALF_UP));
                option.put("etaMinDays", rate.etaMinDays());
                option.put("etaMaxDays", rate.etaMaxDays());
                options.add(option);
            }
        }
        if (options.isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "SHIPPING_NOT_SERVICEABLE",
                    "Shipping is not serviceable for the supplied address.");
        }
        options.sort((a, b) -> ((BigDecimal) a.get("shippingFee")).compareTo((BigDecimal) b.get("shippingFee")));
        Map<String, Object> best = new LinkedHashMap<>(options.get(0));
        best.put("options", options);
        return best;
    }

    private void validateCouponRequest(CouponRequest request) {
        if (request == null || isBlank(request.code()) || isBlank(request.discountType())
                || request.discountValue() == null || request.discountValue().compareTo(BigDecimal.ZERO) <= 0
                || isBlank(request.startsAt()) || isBlank(request.endsAt())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Coupon code, discount, start and end time are required.");
        }
        if (!DISCOUNT_TYPES.contains(request.discountType().trim().toUpperCase(Locale.ROOT))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DISCOUNT_TYPE",
                    "Discount type must be PERCENT or FIXED.");
        }
        Instant start = parseInstant(request.startsAt());
        Instant end = parseInstant(request.endsAt());
        if (!end.isAfter(start)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Coupon end time must be after start time.");
        }
    }

    private void validatePromotion(PromotionRequest request) {
        if (request == null || isBlank(request.name()) || isBlank(request.discountType())
                || request.discountValue() == null || request.discountValue().compareTo(BigDecimal.ZERO) <= 0
                || isBlank(request.startsAt()) || isBlank(request.endsAt())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Promotion name, discount, start and end time are required.");
        }
        if ((request.applicableProductId() == null && request.applicableCategoryId() == null)
                || (request.applicableProductId() != null && request.applicableCategoryId() != null)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Set exactly one of applicableProductId or applicableCategoryId.");
        }
        if (!DISCOUNT_TYPES.contains(request.discountType().trim().toUpperCase(Locale.ROOT))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DISCOUNT_TYPE",
                    "Discount type must be PERCENT or FIXED.");
        }
        Instant start = parseInstant(request.startsAt());
        Instant end = parseInstant(request.endsAt());
        if (!end.isAfter(start)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Promotion end time must be after start time.");
        }
    }

    private Instant parseInstant(String value) {
        try {
            return OffsetDateTime.parse(value.trim()).toInstant();
        } catch (RuntimeException ex) {
            try {
                return Instant.parse(value.trim());
            } catch (RuntimeException ignored) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_TIMESTAMP",
                        "Timestamp must use ISO-8601 format.");
            }
        }
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static final class LocalDateNow {
        Instant instant() {
            return Instant.now();
        }
    }
}
