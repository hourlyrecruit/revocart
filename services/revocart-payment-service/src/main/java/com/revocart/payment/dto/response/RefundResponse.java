package com.revocart.payment.dto.response;
import com.revocart.payment.domain.RefundStatus; import java.math.BigDecimal; import java.util.UUID;
public record RefundResponse(UUID refundId,UUID paymentId,String gatewayRefundRef,BigDecimal amount,RefundStatus status,String reason) {}
