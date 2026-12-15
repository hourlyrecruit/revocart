package com.revocart.orderfulfillment.fulfillment;

import com.revocart.orderfulfillment.config.CarrierProperties;
import com.revocart.orderfulfillment.domain.ShipmentStatus;
import com.revocart.orderfulfillment.entity.Shipment;
import com.revocart.orderfulfillment.entity.ShipmentTrackingEvent;
import com.revocart.orderfulfillment.repository.OrderRepository;
import com.revocart.orderfulfillment.repository.OrderStatusHistoryRepository;
import com.revocart.orderfulfillment.repository.OutboxEventRepository;
import com.revocart.orderfulfillment.repository.ShipmentRepository;
import com.revocart.orderfulfillment.repository.ShipmentTrackingEventRepository;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CarrierWebhookTest {
    @Test
    void failsClosedWhenSecretIsAbsent() {
        CarrierProperties properties=new CarrierProperties();
        CarrierWebhook webhook=new CarrierWebhook(properties,mock(ShipmentRepository.class),
            mock(ShipmentTrackingEventRepository.class),new ObjectMapper(),mock(OrderRepository.class),
            mock(OrderStatusHistoryRepository.class),mock(OutboxEventRepository.class));
        assertThatThrownBy(() -> webhook.process("carrier","signature","{}"))
            .isInstanceOf(ResponseStatusException.class)
            .hasMessageContaining("not configured");
    }

    @Test
    void duplicateCarrierEventIsIgnored() throws Exception {
        CarrierProperties properties=new CarrierProperties();
        properties.setWebhookSecret("test-secret");
        ShipmentRepository shipments=mock(ShipmentRepository.class);
        ShipmentTrackingEventRepository tracking=mock(ShipmentTrackingEventRepository.class);
        UUID shipmentId=UUID.randomUUID();
        Shipment shipment=new Shipment();shipment.setId(shipmentId);shipment.setTrackingNumber("AWB123");
        shipment.setStatus(ShipmentStatus.CREATED);shipment.setDirection("OUTBOUND");
        when(shipments.findByTrackingNumber("AWB123")).thenReturn(Optional.of(shipment));
        when(tracking.findByShipmentIdAndCarrierEventId(shipmentId,"evt-1"))
            .thenReturn(Optional.of(new ShipmentTrackingEvent()));
        CarrierWebhook webhook=new CarrierWebhook(properties,shipments,tracking,new ObjectMapper(),
            mock(OrderRepository.class),mock(OrderStatusHistoryRepository.class),mock(OutboxEventRepository.class));
        String body="{\"eventId\":\"evt-1\",\"trackingNumber\":\"AWB123\",\"status\":\"IN_TRANSIT\"}";
        Mac mac=Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("test-secret".getBytes(StandardCharsets.UTF_8),"HmacSHA256"));
        String signature=HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
        webhook.process("carrier",signature,body);
        verify(tracking).findByShipmentIdAndCarrierEventId(shipmentId,"evt-1");
        verify(tracking,never()).save(any());
    }
}
