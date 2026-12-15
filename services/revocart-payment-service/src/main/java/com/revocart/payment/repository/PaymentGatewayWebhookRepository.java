package com.revocart.payment.repository;
import com.revocart.payment.entity.PaymentGatewayWebhook; import java.util.Optional; import java.util.UUID; import org.springframework.data.jpa.repository.JpaRepository; import org.springframework.data.jpa.repository.Modifying; import org.springframework.data.jpa.repository.Query; import org.springframework.data.repository.query.Param;
public interface PaymentGatewayWebhookRepository extends JpaRepository<PaymentGatewayWebhook,UUID> {
 Optional<PaymentGatewayWebhook> findByGatewayEventId(String id);
 @Modifying @Query(value="INSERT INTO payment_gateway_webhooks (id,provider,gateway_event_id,event_type,signature_verified,payload_hash,processing_status,received_at) VALUES (:id,'RAZORPAY',:eventId,:eventType,true,:hash,'RECEIVED',now()) ON CONFLICT (gateway_event_id) DO NOTHING",nativeQuery=true) int registerIfAbsent(@Param("id") UUID id,@Param("eventId") String eventId,@Param("eventType") String eventType,@Param("hash") String hash);
 @Modifying @Query(value="UPDATE payment_gateway_webhooks SET processing_status='PROCESSED' WHERE gateway_event_id=:eventId",nativeQuery=true) int markProcessed(@Param("eventId") String eventId);
}
