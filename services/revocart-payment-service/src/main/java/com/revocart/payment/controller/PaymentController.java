package com.revocart.payment.controller;

import com.revocart.payment.dto.request.*; import com.revocart.payment.dto.response.*; import com.revocart.payment.service.PaymentApplicationService;
import jakarta.validation.Valid; import org.springframework.http.*; import org.springframework.security.access.prepost.PreAuthorize; import org.springframework.security.core.Authentication; import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken; import org.springframework.web.bind.annotation.*; import java.util.*;

@RestController @RequestMapping("/api/v1")
public class PaymentController {
 private final PaymentApplicationService service;
 public PaymentController(PaymentApplicationService service){this.service=service;}
 @PostMapping("/internal/payments/intents") @PreAuthorize("hasAuthority('PAYMENT_INTENT_CREATE')")
 public ResponseEntity<PaymentResponse> createIntent(@RequestHeader("Idempotency-Key") String key,@Valid @RequestBody CreatePaymentIntentRequest request){PaymentResponse response=service.createIntent(request,key);return ResponseEntity.status(response.status().name().equals("RECONCILIATION_REQUIRED")?HttpStatus.ACCEPTED:HttpStatus.CREATED).body(response);}
 @GetMapping("/payments/{paymentId}")
 public PaymentResponse getPayment(@PathVariable UUID paymentId,Authentication authentication){JwtAuthenticationToken jwt=(JwtAuthenticationToken)authentication;boolean admin=authentication.getAuthorities().stream().anyMatch(a->Set.of("PAYMENT_READ","ROLE_ADMIN").contains(a.getAuthority()));return service.getPayment(paymentId,jwt.getToken().getSubject(),admin);}
 @PostMapping("/webhooks/payments/razorpay")
 public ResponseEntity<Void> razorpayWebhook(@RequestHeader(value="x-razorpay-event-id",required=false) String eventId,@RequestHeader(value="X-Razorpay-Signature",required=false) String signature,@RequestBody byte[] body){service.processRazorpayWebhook(eventId,signature,body);return ResponseEntity.ok().build();}
 @PostMapping("/admin/payments/{paymentId}/refunds") @PreAuthorize("hasAuthority('PAYMENT_REFUND')")
 public ResponseEntity<RefundResponse> refund(@PathVariable UUID paymentId,@RequestHeader("Idempotency-Key") String key,@Valid @RequestBody CreateRefundRequest request,Authentication auth){return ResponseEntity.status(HttpStatus.CREATED).body(service.initiateRefund(paymentId,request,key,auth.getName()));}
 @PostMapping("/admin/payments/{paymentId}/reconcile") @PreAuthorize("hasAuthority('PAYMENT_RECONCILE')")
 public PaymentResponse reconcile(@PathVariable UUID paymentId){return service.reconcile(paymentId);}
 @PostMapping("/admin/partner-payouts") @PreAuthorize("hasAuthority('PAYOUT_EXECUTE')")
 public ResponseEntity<Map<String,Object>> partnerPayout(@RequestHeader("Idempotency-Key") String key,@Valid @RequestBody CreatePartnerPayoutRequest request,Authentication auth){return ResponseEntity.status(HttpStatus.CREATED).body(service.recordPartnerPayout(request,key,auth.getName()));}
}
