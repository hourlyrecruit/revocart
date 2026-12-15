package com.revocart.pricingcheckout.service;

import com.revocart.pricingcheckout.dto.request.CreatePromotionRequest;
import com.revocart.pricingcheckout.dto.request.SetPriceRequest;
import com.revocart.pricingcheckout.dto.response.PriceResponse;
import com.revocart.pricingcheckout.dto.response.PromotionResponse;
import com.revocart.pricingcheckout.entity.OutboxEvent;
import com.revocart.pricingcheckout.entity.PriceAuditLog;
import com.revocart.pricingcheckout.entity.Promotion;
import com.revocart.pricingcheckout.entity.PromotionAuditLog;
import com.revocart.pricingcheckout.entity.RetailPrice;
import com.revocart.pricingcheckout.exception.ServiceException;
import com.revocart.pricingcheckout.repository.OutboxEventRepository;
import com.revocart.pricingcheckout.repository.PriceAuditLogRepository;
import com.revocart.pricingcheckout.repository.PromotionRepository;
import com.revocart.pricingcheckout.repository.PromotionAuditLogRepository;
import com.revocart.pricingcheckout.repository.RetailPriceRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class PricingService {
    private final RetailPriceRepository prices;
    private final PriceAuditLogRepository audits;
    private final PromotionRepository promotions;
    private final PromotionAuditLogRepository promotionAudits;
    private final OutboxEventRepository outbox;
    private final ObjectMapper objectMapper;
    private final String defaultCurrency;

    public PricingService(RetailPriceRepository prices, PriceAuditLogRepository audits,
                          PromotionRepository promotions, PromotionAuditLogRepository promotionAudits,
                          OutboxEventRepository outbox,
                          ObjectMapper objectMapper, @Value("${revocart.pricing.currency:INR}") String defaultCurrency) {
        this.prices = prices; this.audits = audits; this.promotions = promotions;
        this.promotionAudits = promotionAudits; this.outbox = outbox;
        this.objectMapper = objectMapper; this.defaultCurrency = defaultCurrency;
    }

    @Transactional(readOnly = true)
    public PriceResponse activePrice(UUID productId) {
        Instant now = Instant.now();
        RetailPrice price = prices.findActive(productId, now).stream().findFirst()
                .orElseThrow(() -> ServiceException.notFound("No active retail price exists for this product."));
        BigDecimal discount = promotions.findActiveCampaigns(now, productId).stream()
                .map(p -> discount(price.getSellingPrice(), p.getDiscountType(), p.getDiscountValue()))
                .max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        return new PriceResponse(productId, price.getBaseMrp(), price.getSellingPrice(), price.getCurrency(),
                discount, price.getSellingPrice().subtract(discount), price.getEffectiveFrom(), price.getEffectiveTo());
    }

    @Transactional
    public PriceResponse setPrice(UUID productId, UUID actorId, SetPriceRequest request) {
        if (request.baseMrp() != null && request.baseMrp().compareTo(request.sellingPrice()) < 0) {
            throw ServiceException.invalid("Base MRP cannot be lower than the selling price.");
        }
        Instant now = Instant.now();
        RetailPrice current = prices.lockCurrent(productId).stream().findFirst().orElse(null);
        if (current != null) {
            current.setEffectiveTo(now);
            prices.saveAndFlush(current);
        }
        String currency = request.currency() == null ? defaultCurrency : request.currency();
        RetailPrice next = prices.save(new RetailPrice(productId, request.baseMrp(),
                request.sellingPrice().setScale(2, RoundingMode.HALF_UP), currency, now));
        audits.save(new PriceAuditLog(productId, actorId, current == null ? "CREATED" : "UPDATED",
                current == null ? null : current.getBaseMrp(),
                current == null ? null : current.getSellingPrice(),
                request.baseMrp(), request.sellingPrice()));
        emit("PriceOrPromotionChanged", "revocart.pricing.updated.v1", productId,
                "{\"eventType\":\"PriceOrPromotionChanged\",\"productId\":\"" + productId + "\"}");
        return new PriceResponse(productId, next.getBaseMrp(), next.getSellingPrice(), next.getCurrency(),
                BigDecimal.ZERO, next.getSellingPrice(), next.getEffectiveFrom(), next.getEffectiveTo());
    }

    @Transactional
    public PromotionResponse createPromotion(CreatePromotionRequest request, String idempotencyKey, UUID actorId) {
        if (request.endsAt() != null && !request.endsAt().isAfter(request.startsAt())) {
            throw ServiceException.invalid("Promotion end time must be after its start time.");
        }
        if (request.discountType() == CreatePromotionRequest.DiscountType.PERCENTAGE
                && request.discountValue().compareTo(BigDecimal.valueOf(100)) > 0) {
            throw ServiceException.invalid("Percentage discount cannot exceed 100.");
        }
        if (request.type() == CreatePromotionRequest.PromotionType.COUPON
                && (request.code() == null || request.code().isBlank())) {
            throw ServiceException.invalid("Coupon promotions require a coupon code.");
        }
        if (request.type() == CreatePromotionRequest.PromotionType.CAMPAIGN
                && request.code() != null && !request.code().isBlank()) {
            throw ServiceException.invalid("Campaign promotions cannot use a coupon code.");
        }
        String fingerprint = fingerprint(request);
        var existing = promotions.findByCreationIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            if (!fingerprint.equals(existing.get().getRequestFingerprint())) {
                throw ServiceException.conflict("Idempotency-Key was already used with a different promotion request.");
            }
            return response(existing.get());
        }
        String normalizedCode = request.code() == null ? null : request.code().trim().toUpperCase();
        if (normalizedCode != null && promotions.findByCodeIgnoreCase(normalizedCode).isPresent()) {
            throw ServiceException.conflict("Promotion code already exists.");
        }
        Promotion promotion = promotions.save(new Promotion(normalizedCode, request.name(),
                request.type().name(), request.discountType().name(), request.discountValue(),
                request.productId(), request.maxTotalUses(), request.maxUsesPerBuyer(),
                request.startsAt(), request.endsAt(), idempotencyKey, fingerprint));
        promotionAudits.save(new PromotionAuditLog(promotion.getId(), actorId, "CREATED",
                promotion.getCode(), objectMapper.writeValueAsString(request)));
        emit("PriceOrPromotionChanged", "revocart.pricing.updated.v1", promotion.getId(),
                "{\"eventType\":\"PriceOrPromotionChanged\",\"promotionId\":\"" + promotion.getId() + "\"}");
        return response(promotion);
    }

    static BigDecimal discount(BigDecimal amount, String type, BigDecimal value) {
        BigDecimal result = "PERCENTAGE".equals(type)
                ? amount.multiply(value).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)
                : value.setScale(2, RoundingMode.HALF_UP);
        return result.min(amount).max(BigDecimal.ZERO);
    }

    private void emit(String eventType, String topic, UUID aggregateId, String payload) {
        outbox.save(new OutboxEvent(eventType, topic, aggregateId, payload));
    }

    private PromotionResponse response(Promotion promotion) {
        return new PromotionResponse(promotion.getId(), promotion.getCode(), promotion.getName(),
                promotion.getPromotionType(), promotion.getDiscountType(), promotion.getDiscountValue(),
                promotion.getProductId(), promotion.getStartsAt(), promotion.getEndsAt());
    }

    private String fingerprint(Object value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(objectMapper.writeValueAsString(value).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception ex) {
            throw new IllegalStateException("Could not fingerprint request.", ex);
        }
    }
}
