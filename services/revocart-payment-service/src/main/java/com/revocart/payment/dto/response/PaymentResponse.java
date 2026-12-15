package com.revocart.payment.dto.response;
import com.revocart.payment.domain.PaymentStatus; import java.math.BigDecimal; import java.time.Instant; import java.util.UUID;
public record PaymentResponse(UUID paymentId,UUID orderId,UUID buyerId,String gatewayProvider,String gatewayOrderRef,String gatewayPaymentRef,BigDecimal amount,String currency,PaymentStatus status,Instant createdAt) {}
