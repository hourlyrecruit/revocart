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

    private final EntityManager em;

    public PricingRepository(EntityManager em) {
        this.em = em;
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
            List<Tuple> ids = queryTuples("SELECT id FROM tax_configurations WHERE category_id = ?", request.categoryId());
            existingId = ids.isEmpty() ? null : ids.get(0).get("id", UUID.class);
        } else {
            List<Tuple> ids = queryTuples("SELECT id FROM tax_configurations WHERE product_id = ?", request.productId());
            existingId = ids.isEmpty() ? null : ids.get(0).get("id", UUID.class);
        }
        if (existingId == null) {
            UUID id = UUID.randomUUID();
            em.createNativeQuery("""
                    INSERT INTO tax_configurations (id, category_id, product_id, hsn_sac, gst_rate, active,
                        created_by, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, TRUE, ?, NOW(), NOW())
                    """)
                    .setParameter(1, id)
                    .setParameter(2, request.categoryId())
                    .setParameter(3, request.productId())
                    .setParameter(4, request.hsnSac().trim())
                    .setParameter(5, request.gstRate())
                    .setParameter(6, actorId)
                    .executeUpdate();
            return getTaxConfiguration(id);
        }
        em.createNativeQuery("""
                UPDATE tax_configurations SET hsn_sac = ?, gst_rate = ?, active = TRUE, updated_at = NOW()
                WHERE id = ?
                """)
                .setParameter(1, request.hsnSac().trim())
                .setParameter(2, request.gstRate())
                .setParameter(3, existingId)
                .executeUpdate();
        return getTaxConfiguration(existingId);
    }

    @Transactional(readOnly = true)
    public List<TaxConfigurationResponse> listTaxConfigurations() {
        List<Tuple> rows = queryTuples("SELECT * FROM tax_configurations ORDER BY created_at DESC");
        List<TaxConfigurationResponse> out = new ArrayList<>();
        for (Tuple t : rows) out.add(PricingMapper.mapTax(t));
        return out;
    }

    @Transactional(readOnly = true)
    public TaxConfigurationResponse getTaxConfiguration(UUID id) {
        List<Tuple> rows = queryTuples("SELECT * FROM tax_configurations WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "TAX_CONFIGURATION_NOT_FOUND",
                    "Tax configuration was not found.");
        }
        return PricingMapper.mapTax(rows.get(0));
    }

    @Transactional
    public TaxConfigurationResponse setTaxActive(UUID id, boolean active) {
        getTaxConfiguration(id);
        em.createNativeQuery("UPDATE tax_configurations SET active = ?, updated_at = NOW() WHERE id = ?")
                .setParameter(1, active).setParameter(2, id).executeUpdate();
        return getTaxConfiguration(id);
    }

    @Transactional
    public GstRegistrationResponse saveGstRegistration(UUID actorId, GstRegistrationRequest request) {
        if (request == null || isBlank(request.legalBusinessName()) || isBlank(request.businessAddress())
                || isBlank(request.gstin()) || isBlank(request.state())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Legal business name, address, GSTIN and state are required.");
        }
        List<Tuple> existing = queryTuples("SELECT id FROM gst_registration WHERE active = TRUE LIMIT 1");
        UUID id = existing.isEmpty() ? UUID.randomUUID() : existing.get(0).get("id", UUID.class);
        if (existing.isEmpty()) {
            em.createNativeQuery("""
                    INSERT INTO gst_registration (id, legal_business_name, business_address, gstin, state,
                        state_code, invoice_series_prefix, active, updated_by, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, TRUE, ?, NOW())
                    """)
                    .setParameter(1, id)
                    .setParameter(2, request.legalBusinessName().trim())
                    .setParameter(3, request.businessAddress().trim())
                    .setParameter(4, request.gstin().trim().toUpperCase(Locale.ROOT))
                    .setParameter(5, request.state().trim())
                    .setParameter(6, blankToNull(request.stateCode()))
                    .setParameter(7, isBlank(request.invoiceSeriesPrefix()) ? "RC-INV" : request.invoiceSeriesPrefix().trim())
                    .setParameter(8, actorId)
                    .executeUpdate();
        } else {
            em.createNativeQuery("""
                    UPDATE gst_registration SET legal_business_name = ?, business_address = ?, gstin = ?,
                        state = ?, state_code = ?, invoice_series_prefix = ?, updated_by = ?, updated_at = NOW()
                    WHERE id = ?
                    """)
                    .setParameter(1, request.legalBusinessName().trim())
                    .setParameter(2, request.businessAddress().trim())
                    .setParameter(3, request.gstin().trim().toUpperCase(Locale.ROOT))
                    .setParameter(4, request.state().trim())
                    .setParameter(5, blankToNull(request.stateCode()))
                    .setParameter(6, isBlank(request.invoiceSeriesPrefix()) ? "RC-INV" : request.invoiceSeriesPrefix().trim())
                    .setParameter(7, actorId)
                    .setParameter(8, id)
                    .executeUpdate();
        }
        return getGstRegistration();
    }

    @Transactional(readOnly = true)
    public GstRegistrationResponse getGstRegistration() {
        List<Tuple> rows = queryTuples(
                "SELECT * FROM gst_registration WHERE active = TRUE ORDER BY updated_at DESC LIMIT 1");
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "GST_CONFIGURATION_NOT_FOUND",
                    "GST registration details are not configured.");
        }
        return PricingMapper.mapGstRegistration(rows.get(0));
    }

    @Transactional
    public CouponResponse createCoupon(UUID actorId, CouponRequest request) {
        validateCouponRequest(request);
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        Long exists = singleLong("SELECT COUNT(*) FROM coupons WHERE code = ?", code);
        if (exists != null && exists > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "COUPON_CODE_EXISTS", "Coupon code already exists.");
        }
        UUID id = UUID.randomUUID();
        em.createNativeQuery("""
                INSERT INTO coupons (id, code, description, discount_type, discount_value, min_order_amount,
                    max_discount_amount, applicable_product_id, applicable_category_id, starts_at, ends_at,
                    usage_limit, per_user_limit, active, created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, TRUE, ?, NOW(), NOW())
                """)
                .setParameter(1, id)
                .setParameter(2, code)
                .setParameter(3, blankToNull(request.description()))
                .setParameter(4, request.discountType().trim().toUpperCase(Locale.ROOT))
                .setParameter(5, request.discountValue())
                .setParameter(6, request.minOrderAmount() == null ? BigDecimal.ZERO : request.minOrderAmount())
                .setParameter(7, request.maxDiscountAmount())
                .setParameter(8, request.applicableProductId())
                .setParameter(9, request.applicableCategoryId())
                .setParameter(10, Timestamp.from(parseInstant(request.startsAt())))
                .setParameter(11, Timestamp.from(parseInstant(request.endsAt())))
                .setParameter(12, request.usageLimit() == null || request.usageLimit() <= 0 ? null : request.usageLimit())
                .setParameter(13, request.perUserLimit() == null || request.perUserLimit() <= 0 ? 1 : request.perUserLimit())
                .setParameter(14, actorId)
                .executeUpdate();
        return getCoupon(id);
    }

    @Transactional
    public CouponResponse setCouponActive(UUID id, boolean active) {
        getCoupon(id);
        em.createNativeQuery("UPDATE coupons SET active = ?, updated_at = NOW() WHERE id = ?")
                .setParameter(1, active).setParameter(2, id).executeUpdate();
        return getCoupon(id);
    }

    @Transactional(readOnly = true)
    public List<CouponResponse> listCoupons() {
        List<Tuple> rows = queryTuples("SELECT * FROM coupons ORDER BY created_at DESC");
        List<CouponResponse> out = new ArrayList<>();
        for (Tuple t : rows) out.add(PricingMapper.mapCoupon(t));
        return out;
    }

    @Transactional(readOnly = true)
    public CouponResponse getCoupon(UUID id) {
        List<Tuple> rows = queryTuples("SELECT * FROM coupons WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "COUPON_NOT_FOUND", "Coupon was not found.");
        }
        return PricingMapper.mapCoupon(rows.get(0));
    }

    @Transactional
    public PromotionResponse createPromotion(UUID actorId, PromotionRequest request) {
        validatePromotion(request);
        UUID id = UUID.randomUUID();
        em.createNativeQuery("""
                INSERT INTO promotion_rules (id, name, applicable_product_id, applicable_category_id,
                    discount_type, discount_value, min_quantity, max_discount_amount, starts_at, ends_at,
                    priority, active, created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, TRUE, ?, NOW(), NOW())
                """)
                .setParameter(1, id)
                .setParameter(2, request.name().trim())
                .setParameter(3, request.applicableProductId())
                .setParameter(4, request.applicableCategoryId())
                .setParameter(5, request.discountType().trim().toUpperCase(Locale.ROOT))
                .setParameter(6, request.discountValue())
                .setParameter(7, request.minQuantity() == null || request.minQuantity() <= 0 ? 1 : request.minQuantity())
                .setParameter(8, request.maxDiscountAmount())
                .setParameter(9, Timestamp.from(parseInstant(request.startsAt())))
                .setParameter(10, Timestamp.from(parseInstant(request.endsAt())))
                .setParameter(11, request.priority() == null ? 0 : request.priority())
                .setParameter(12, actorId)
                .executeUpdate();
        return getPromotion(id);
    }

    @Transactional
    public PromotionResponse setPromotionActive(UUID id, boolean active) {
        getPromotion(id);
        em.createNativeQuery("UPDATE promotion_rules SET active = ?, updated_at = NOW() WHERE id = ?")
                .setParameter(1, active).setParameter(2, id).executeUpdate();
        return getPromotion(id);
    }

    @Transactional(readOnly = true)
    public List<PromotionResponse> listPromotions() {
        List<Tuple> rows = queryTuples("SELECT * FROM promotion_rules ORDER BY priority DESC, created_at DESC");
        List<PromotionResponse> out = new ArrayList<>();
        for (Tuple t : rows) out.add(PricingMapper.mapPromotion(t));
        return out;
    }

    @Transactional(readOnly = true)
    public PromotionResponse getPromotion(UUID id) {
        List<Tuple> rows = queryTuples("SELECT * FROM promotion_rules WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PROMOTION_NOT_FOUND", "Promotion rule was not found.");
        }
        return PricingMapper.mapPromotion(rows.get(0));
    }

    @Transactional
    public ShippingZoneResponse createShippingZone(ShippingZoneRequest request) {
        if (request == null || isBlank(request.name())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Zone name is required.");
        }
        UUID id = UUID.randomUUID();
        em.createNativeQuery("""
                INSERT INTO shipping_zones (id, name, country, state, city, pincode_prefix, active, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, TRUE, NOW(), NOW())
                """)
                .setParameter(1, id)
                .setParameter(2, request.name().trim())
                .setParameter(3, isBlank(request.country()) ? "India" : request.country().trim())
                .setParameter(4, blankToNull(request.state()))
                .setParameter(5, blankToNull(request.city()))
                .setParameter(6, blankToNull(request.pincodePrefix()))
                .executeUpdate();
        return getShippingZone(id);
    }

    @Transactional(readOnly = true)
    public List<ShippingZoneResponse> listShippingZones() {
        List<Tuple> rows = queryTuples("SELECT * FROM shipping_zones ORDER BY name");
        List<ShippingZoneResponse> out = new ArrayList<>();
        for (Tuple t : rows) out.add(PricingMapper.mapZone(t));
        return out;
    }

    @Transactional(readOnly = true)
    public ShippingZoneResponse getShippingZone(UUID id) {
        List<Tuple> rows = queryTuples("SELECT * FROM shipping_zones WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "SHIPPING_ZONE_NOT_FOUND", "Shipping zone was not found.");
        }
        return PricingMapper.mapZone(rows.get(0));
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
        em.createNativeQuery("""
                INSERT INTO shipping_rates (id, zone_id, rate_type, courier_provider, base_rate,
                    free_shipping_threshold, subsidy_type, subsidy_value, eta_min_days, eta_max_days,
                    active, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, TRUE, NOW(), NOW())
                """)
                .setParameter(1, id)
                .setParameter(2, request.zoneId())
                .setParameter(3, rateType)
                .setParameter(4, blankToNull(request.courierProvider()))
                .setParameter(5, request.baseRate())
                .setParameter(6, request.freeShippingThreshold())
                .setParameter(7, subsidy)
                .setParameter(8, subsidyValue)
                .setParameter(9, minDays)
                .setParameter(10, maxDays)
                .executeUpdate();
        return getShippingRate(id);
    }

    @Transactional(readOnly = true)
    public List<ShippingRateResponse> listShippingRates(UUID zoneId) {
        List<Tuple> rows;
        if (zoneId != null) {
            rows = queryTuples("SELECT * FROM shipping_rates WHERE zone_id = ? ORDER BY base_rate", zoneId);
        } else {
            rows = queryTuples("SELECT * FROM shipping_rates ORDER BY zone_id, base_rate");
        }
        List<ShippingRateResponse> out = new ArrayList<>();
        for (Tuple t : rows) out.add(PricingMapper.mapRate(t));
        return out;
    }

    @Transactional(readOnly = true)
    public ShippingRateResponse getShippingRate(UUID id) {
        List<Tuple> rows = queryTuples("SELECT * FROM shipping_rates WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "SHIPPING_RATE_NOT_FOUND", "Shipping rate was not found.");
        }
        return PricingMapper.mapRate(rows.get(0));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> quoteShipping(String pincode, String city, String state, BigDecimal subtotal) {
        return shippingQuote(pincode, city, state, subtotal == null ? BigDecimal.ZERO : subtotal);
    }

    // Pricing core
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
            BigDecimal tax = taxable.multiply(pl.taxRate().gstRate())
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

    // coupon/promotion/shipping internals
    @Transactional
    public CouponRedemptionResponse reserveCoupon(UUID couponId, UUID userId, String checkoutReference,
                                                  BigDecimal discountAmount) {
        if (couponId == null) {
            return null;
        }
        // Lock the coupon row first so every reservation, replay and count check serializes.
        Tuple couponRow = lockCoupon(couponId);
        // Idempotent replay: the same checkout reference must return the existing redemption.
        List<Tuple> existingRows = queryTuples(
                "SELECT * FROM coupon_redemptions WHERE checkout_reference = ?", checkoutReference);
        if (!existingRows.isEmpty()) {
            return PricingMapper.mapCouponRedemption(existingRows.get(0), checkoutReference);
        }
        Object usageLimitObj = couponRow.get("usage_limit");
        Integer usageLimit = usageLimitObj == null ? null : ((Number) usageLimitObj).intValue();
        int perUserLimit = ((Number) couponRow.get("per_user_limit")).intValue();
        if (usageLimit != null) {
            Long totalUses = singleLong("""
                    SELECT COUNT(*) FROM coupon_redemptions
                    WHERE coupon_id = ? AND status IN ('RESERVED', 'CONFIRMED')
                    """, couponId);
            if (totalUses != null && totalUses >= usageLimit) {
                throw new ApiException(HttpStatus.CONFLICT, "COUPON_USAGE_LIMIT_REACHED",
                        "Coupon usage limit has been reached.");
            }
        }
        Long userUses = singleLong("""
                SELECT COUNT(*) FROM coupon_redemptions
                WHERE coupon_id = ? AND user_id = ? AND status IN ('RESERVED', 'CONFIRMED')
                """, couponId, userId);
        if (userUses != null && userUses >= perUserLimit) {
            throw new ApiException(HttpStatus.CONFLICT, "COUPON_USER_LIMIT_REACHED",
                    "Coupon usage limit for this account has been reached.");
        }
        em.createNativeQuery("""
                INSERT INTO coupon_redemptions (id, coupon_id, user_id, checkout_reference, discount_amount,
                    status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, 'RESERVED', NOW(), NOW())
                ON CONFLICT (checkout_reference) DO NOTHING
                """)
                .setParameter(1, UUID.randomUUID())
                .setParameter(2, couponId)
                .setParameter(3, userId)
                .setParameter(4, checkoutReference)
                .setParameter(5, discountAmount)
                .executeUpdate();
        List<Tuple> rows = queryTuples(
                "SELECT * FROM coupon_redemptions WHERE checkout_reference = ?", checkoutReference);
        if (rows.isEmpty()) return null;
        return PricingMapper.mapCouponRedemption(rows.get(0), checkoutReference);
    }

    @Transactional
    public void confirmCoupon(String checkoutReference, UUID orderId) {
        List<Tuple> rows = queryTuples(
                "SELECT coupon_id FROM coupon_redemptions WHERE checkout_reference = ?", checkoutReference);
        if (rows.isEmpty()) {
            return;
        }
        UUID couponId = (UUID) rows.get(0).get("coupon_id");
        // Lock the coupon row so confirmation cannot race with reservation counts.
        lockCoupon(couponId);
        em.createNativeQuery("""
                UPDATE coupon_redemptions SET status = 'CONFIRMED', order_id = ?, updated_at = NOW()
                WHERE checkout_reference = ? AND status = 'RESERVED'
                """)
                .setParameter(1, orderId)
                .setParameter(2, checkoutReference)
                .executeUpdate();
    }

    @Transactional
    public void cancelCoupon(String checkoutReference) {
        List<Tuple> rows = queryTuples(
                "SELECT coupon_id FROM coupon_redemptions WHERE checkout_reference = ?", checkoutReference);
        if (rows.isEmpty()) {
            return;
        }
        UUID couponId = (UUID) rows.get(0).get("coupon_id");
        // Lock the coupon row so cancellation cannot race with reservation counts.
        lockCoupon(couponId);
        em.createNativeQuery("""
                UPDATE coupon_redemptions SET status = 'CANCELLED', updated_at = NOW()
                WHERE checkout_reference = ? AND status = 'RESERVED'
                """)
                .setParameter(1, checkoutReference)
                .executeUpdate();
    }

    // private helpers
    private Tuple lockCoupon(UUID couponId) {
        List<Tuple> rows = queryTuples(
                "SELECT id, usage_limit, per_user_limit FROM coupons WHERE id = ? FOR UPDATE", couponId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "COUPON_NOT_FOUND", "Coupon was not found.");
        }
        return rows.get(0);
    }

    private BigDecimal bestPromotionDiscount(UUID productId, UUID categoryId, int quantity, BigDecimal base, Instant now) {
        List<Tuple> rows = queryTuples("""
                SELECT * FROM promotion_rules
                WHERE active = TRUE AND starts_at <= ? AND ends_at >= ?
                  AND min_quantity <= ?
                  AND (
                        (applicable_product_id = ? AND applicable_product_id IS NOT NULL)
                        OR (applicable_category_id = ? AND applicable_category_id IS NOT NULL)
                        OR (applicable_product_id IS NULL AND applicable_category_id IS NULL)
                  )
                ORDER BY priority DESC, created_at DESC, id
                """, Timestamp.from(now), Timestamp.from(now), quantity, productId,
                categoryId == null ? new UUID(0, 0) : categoryId);
        List<PricingService.PromotionRow> promotions = new ArrayList<>();
        for (Tuple t : rows) promotions.add(PricingMapper.mapPromotionRow(t));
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
        List<Tuple> rows = queryTuples("SELECT * FROM coupons WHERE UPPER(code) = ?",
                code.trim().toUpperCase(Locale.ROOT));
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "COUPON_NOT_FOUND", "Coupon code was not found.");
        }
        PricingService.CouponRow coupon = PricingMapper.mapCouponRow(rows.get(0));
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
        Long userUses = singleLong("""
                SELECT COUNT(*) FROM coupon_redemptions
                WHERE coupon_id = ? AND user_id = ? AND status IN ('RESERVED', 'CONFIRMED')
                """, coupon.id(), userId);
        if (userUses != null && userUses >= coupon.perUserLimit()) {
            throw new ApiException(HttpStatus.CONFLICT, "COUPON_USER_LIMIT_REACHED",
                    "Coupon usage limit for this account has been reached.");
        }
        if (coupon.usageLimit() != null) {
            Long totalUses = singleLong("""
                    SELECT COUNT(*) FROM coupon_redemptions
                    WHERE coupon_id = ? AND status IN ('RESERVED', 'CONFIRMED')
                    """, coupon.id());
            if (totalUses != null && totalUses >= coupon.usageLimit()) {
                throw new ApiException(HttpStatus.CONFLICT, "COUPON_USAGE_LIMIT_REACHED",
                        "Coupon usage limit has been reached.");
            }
        }
        return coupon;
    }

    private PricingService.TaxRate findTaxRate(UUID productId, UUID categoryId) {
        List<Tuple> rows = queryTuples("""
                SELECT hsn_sac, gst_rate FROM tax_configurations
                WHERE active = TRUE AND ((product_id = ?) OR (CAST(? AS uuid) IS NOT NULL AND category_id = ?))
                ORDER BY CASE WHEN product_id = ? THEN 0 ELSE 1 END LIMIT 1
                """, productId, categoryId, categoryId, productId);
        if (rows.isEmpty()) return null;
        return PricingMapper.mapTaxRate(rows.get(0));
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
        List<Tuple> rows = queryTuples(
                "SELECT * FROM gst_registration WHERE active = TRUE ORDER BY updated_at DESC LIMIT 1");
        return rows.isEmpty() ? null : PricingMapper.mapGstRegistration(rows.get(0));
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
        List<Tuple> zoneRows = queryTuples("""
                SELECT * FROM shipping_zones WHERE active = TRUE ORDER BY
                    CASE WHEN pincode_prefix IS NOT NULL THEN 0 WHEN city IS NOT NULL THEN 1 WHEN state IS NOT NULL THEN 2 ELSE 3 END
                """);
        List<PricingService.ZoneRow> zones = new ArrayList<>();
        for (Tuple t : zoneRows) zones.add(PricingMapper.mapZoneRow(t));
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
            List<Tuple> rateRows = queryTuples(
                    "SELECT * FROM shipping_rates WHERE zone_id = ? AND active = TRUE ORDER BY base_rate", zone.id());
            List<PricingService.RateRow> rates = new ArrayList<>();
            for (Tuple t : rateRows) rates.add(PricingMapper.mapRateRow(t));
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
                || request.startsAt() == null || request.endsAt() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Invalid coupon request.");
        }
        validateDiscountType(request.discountType());
        if (request.minOrderAmount() != null && request.minOrderAmount().compareTo(BigDecimal.ZERO) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Minimum order amount cannot be negative.");
        }
        validateNonNegative(request.maxDiscountAmount(), "Maximum discount amount");
        validateNonNegative(request.usageLimit(), "Usage limit");
        validateNonNegative(request.perUserLimit(), "Per-user limit");
        validateDateRange(request.startsAt(), request.endsAt());
    }

    private void validatePromotion(PromotionRequest request) {
        if (request == null || isBlank(request.name()) || isBlank(request.discountType())
                || request.discountValue() == null || request.discountValue().compareTo(BigDecimal.ZERO) <= 0
                || request.startsAt() == null || request.endsAt() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Invalid promotion request.");
        }
        validateDiscountType(request.discountType());
        validateNonNegative(request.maxDiscountAmount(), "Maximum discount amount");
        validateNonNegative(request.minQuantity(), "Minimum quantity");
        validateDateRange(request.startsAt(), request.endsAt());
    }

    private void validateDiscountType(String discountType) {
        if (!DISCOUNT_TYPES.contains(discountType.trim().toUpperCase(Locale.ROOT))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Invalid discount type.");
        }
    }

    private void validateNonNegative(Number value, String label) {
        if (value != null && value.doubleValue() < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", label + " cannot be negative.");
        }
    }

    private void validateDateRange(String startsAt, String endsAt) {
        Instant starts = parseInstant(startsAt);
        Instant ends = parseInstant(endsAt);
        if (starts == null || ends == null || !ends.isAfter(starts)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "End time must be after start time.");
        }
    }

    private Instant parseInstant(String value) {
        if (isBlank(value)) return null;
        try {
            return Instant.parse(value.trim());
        } catch (Exception ex) {
            try {
                return OffsetDateTime.parse(value.trim()).toInstant();
            } catch (Exception ex2) {
                try {
                    return java.time.LocalDateTime.parse(value.trim())
                            .atZone(java.time.ZoneOffset.UTC).toInstant();
                } catch (Exception ex3) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATE", "Invalid date format.");
                }
            }
        }
    }

    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    @SuppressWarnings("unchecked")
    private List<Tuple> queryTuples(String sql, Object... params) {
        Query q = em.createNativeQuery(sql, Tuple.class);
        for (int i = 0; i < params.length; i++) {
            q.setParameter(i + 1, params[i]);
        }
        return q.getResultList();
    }

    private Long singleLong(String sql, Object... params) {
        Query q = em.createNativeQuery(sql);
        for (int i = 0; i < params.length; i++) {
            q.setParameter(i + 1, params[i]);
        }
        Object c = q.getSingleResult();
        return c == null ? 0L : ((Number) c).longValue();
    }

    // LocalDateNow helper (preserved from original)
    private static class LocalDateNow {
        private final Instant instant = Instant.now();
        public Instant instant() { return instant; }
    }
}