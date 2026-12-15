package com.revocart.orderfulfillment.fulfillment;
import com.revocart.orderfulfillment.config.CarrierProperties;
import com.revocart.orderfulfillment.domain.ShipmentStatus;
import com.revocart.orderfulfillment.entity.ShipmentTrackingEvent;
import com.revocart.orderfulfillment.repository.ShipmentRepository;
import com.revocart.orderfulfillment.repository.ShipmentTrackingEventRepository;
import com.revocart.orderfulfillment.repository.OrderRepository;
import com.revocart.orderfulfillment.repository.OrderStatusHistoryRepository;
import com.revocart.orderfulfillment.repository.OutboxEventRepository;
import com.revocart.orderfulfillment.entity.OrderStatusHistory;
import com.revocart.orderfulfillment.entity.Order;
import com.revocart.orderfulfillment.domain.OrderStatus;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class CarrierWebhook {
    public record Payload(String eventId,String trackingNumber,String status,String location,String occurredAt){}
    private final CarrierProperties properties;
    private final ShipmentRepository shipments;
    private final ShipmentTrackingEventRepository events;
    private final ObjectMapper mapper;
    private final OrderRepository orders;
    private final OrderStatusHistoryRepository history;
    private final OutboxEventRepository outbox;
    public CarrierWebhook(CarrierProperties properties,ShipmentRepository shipments,ShipmentTrackingEventRepository events,ObjectMapper mapper,
                           OrderRepository orders,OrderStatusHistoryRepository history,OutboxEventRepository outbox){
        this.properties=properties;this.shipments=shipments;this.events=events;this.mapper=mapper;
        this.orders=orders;this.history=history;this.outbox=outbox;
    }
    @Transactional
    public void process(String carrierCode,String signature,String body){
        if(properties.getWebhookSecret()==null||properties.getWebhookSecret().isBlank())
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Carrier webhook secret is not configured");
        if(signature==null||!verify(body,signature))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Invalid carrier webhook signature");
        Payload payload;
        try{payload=mapper.readValue(body,Payload.class);}catch(Exception e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid webhook payload");}
        if(payload.eventId()==null||payload.trackingNumber()==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"eventId and trackingNumber are required");
        var shipment=shipments.findByTrackingNumber(payload.trackingNumber()).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND,"Shipment not found"));
        if(shipment.getCarrierCode()!=null&&!shipment.getCarrierCode().equalsIgnoreCase(carrierCode))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Carrier does not match shipment.");
        if(events.findByShipmentIdAndCarrierEventId(shipment.getId(),payload.eventId()).isPresent())return;
        ShipmentStatus mapped=mapStatus(payload.status());
        ShipmentTrackingEvent event=new ShipmentTrackingEvent();event.setId(UUID.randomUUID());event.setCarrierEventId(payload.eventId());
        event.setCarrierStatus(payload.status());event.setMappedStatus(mapped);event.setLocation(payload.location());
        event.setRawPayload(body);event.setReceivedAt(Instant.now());
        if(payload.occurredAt()!=null&&!payload.occurredAt().isBlank()){
            try{event.setOccurredAt(Instant.parse(payload.occurredAt()));}
            catch(Exception e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid occurredAt timestamp.");}
        }
        shipment.addEvent(event);shipments.save(shipment);
        if(mapped!=null&&isLegal(shipment.getStatus(),mapped)){
            shipment.setStatus(mapped);shipments.save(shipment);
            if("OUTBOUND".equals(shipment.getDirection())){
                updateOrderStatus(shipment.getOrderId(),mapped);
            }
            com.revocart.orderfulfillment.entity.OutboxEvent outboxEvent=
                new com.revocart.orderfulfillment.entity.OutboxEvent();
            outboxEvent.setId(UUID.randomUUID());
            outboxEvent.setAggregateType("Shipment");
            outboxEvent.setAggregateId(shipment.getId());
            outboxEvent.setEventType("DeliveryStatusUpdated");
            outboxEvent.setTopic("revocart.fulfillment.shipment.v1");
            outboxEvent.setPayload("{\"shipmentId\":\""+shipment.getId()+"\",\"orderId\":\""+
                shipment.getOrderId()+"\",\"status\":\""+mapped.name()+"\",\"event\":\"DeliveryStatusUpdated\"}");
            outbox.save(outboxEvent);
        }
    }
    private boolean verify(String body,String signature){
        try{
            Mac mac=Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(properties.getWebhookSecret().getBytes(StandardCharsets.UTF_8),"HmacSHA256"));
            byte[] actual=mac.doFinal(body.getBytes(StandardCharsets.UTF_8));
            String provided=signature.trim();
            if(provided.toLowerCase().startsWith("sha256="))provided=provided.substring(7);
            byte[] expected;
            try{expected=HexFormat.of().parseHex(provided);}catch(Exception e){expected=new byte[0];}
            return expected.length==actual.length&&MessageDigest.isEqual(actual,expected);
        }catch(Exception e){return false;}
    }
    private ShipmentStatus mapStatus(String status){
        if(status==null)return null;
        String s=status.toUpperCase();
        if(s.contains("DELIVER"))return ShipmentStatus.DELIVERED;
        if(s.contains("OUT_FOR")||s.contains("OUT FOR"))return ShipmentStatus.OUT_FOR_DELIVERY;
        if(s.contains("EXCEPTION")||s.contains("FAILED"))return ShipmentStatus.DELIVERY_EXCEPTION;
        if(s.contains("RTO")||s.contains("RETURN"))return ShipmentStatus.RTO_INITIATED;
        if(s.contains("TRANSIT")||s.contains("PICKED"))return ShipmentStatus.IN_TRANSIT;
        if(s.contains("PICKUP"))return ShipmentStatus.PICKUP_SCHEDULED;
        if(s.contains("LABEL"))return ShipmentStatus.LABEL_GENERATED;
        return null;
    }
    private boolean isLegal(ShipmentStatus from,ShipmentStatus to){
        if(from==to)return true;
        return switch(from){
            case CREATED -> to==ShipmentStatus.LABEL_GENERATED||to==ShipmentStatus.PICKUP_SCHEDULED||
                to==ShipmentStatus.IN_TRANSIT||to==ShipmentStatus.CANCELLED;
            case LABEL_GENERATED -> to==ShipmentStatus.PICKUP_SCHEDULED||to==ShipmentStatus.IN_TRANSIT||to==ShipmentStatus.CANCELLED;
            case PICKUP_SCHEDULED -> to==ShipmentStatus.IN_TRANSIT||to==ShipmentStatus.CANCELLED;
            case IN_TRANSIT -> to==ShipmentStatus.OUT_FOR_DELIVERY||to==ShipmentStatus.DELIVERY_EXCEPTION||to==ShipmentStatus.RTO_INITIATED;
            case OUT_FOR_DELIVERY -> to==ShipmentStatus.DELIVERED||to==ShipmentStatus.DELIVERY_EXCEPTION;
            case DELIVERY_EXCEPTION -> to==ShipmentStatus.OUT_FOR_DELIVERY||to==ShipmentStatus.RTO_INITIATED;
            default -> false;
        };
    }
    private void updateOrderStatus(UUID orderId,ShipmentStatus shipmentStatus){
        orders.findById(orderId).ifPresent(order->{
            OrderStatus next=null;
            if(shipmentStatus==ShipmentStatus.IN_TRANSIT||shipmentStatus==ShipmentStatus.OUT_FOR_DELIVERY)
                next=order.getStatus()==OrderStatus.PROCESSING_FULFILLMENT?OrderStatus.SHIPPED:null;
            if(shipmentStatus==ShipmentStatus.DELIVERED&&order.getStatus()!=OrderStatus.DELIVERED)next=OrderStatus.DELIVERED;
            if(next!=null){
                OrderStatus from=order.getStatus();order.setStatus(next);orders.save(order);
                OrderStatusHistory h=new OrderStatusHistory();h.setId(UUID.randomUUID());h.setOrderId(orderId);
                h.setFromStatus(from);h.setToStatus(next);h.setActorType("CARRIER");h.setActorId("carrier");h.setReason("Carrier status update");h.setCreatedAt(Instant.now());
                history.save(h);
            }
        });
    }
}
