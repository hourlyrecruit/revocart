package com.revocart.orderfulfillment.entity;
import com.revocart.orderfulfillment.domain.ShipmentStatus;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
@Entity @Table(name="shipment_tracking_events")
public class ShipmentTrackingEvent {
    @Id private UUID id;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="shipment_id", nullable=false) private Shipment shipment;
    @Column(name="carrier_event_id", nullable=false) private String carrierEventId;
    @Column(name="carrier_status") private String carrierStatus;
    @Enumerated(EnumType.STRING) @Column(name="mapped_status") private ShipmentStatus mappedStatus;
    private String location;
    @Column(name="occurred_at") private Instant occurredAt;
    @Column(name="raw_payload", columnDefinition="text") private String rawPayload;
    @Column(name="received_at", nullable=false) private Instant receivedAt;
    public UUID getId(){return id;} public void setId(UUID v){id=v;}
    public Shipment getShipment(){return shipment;} public void setShipment(Shipment v){shipment=v;}
    public String getCarrierEventId(){return carrierEventId;} public void setCarrierEventId(String v){carrierEventId=v;}
    public String getCarrierStatus(){return carrierStatus;} public void setCarrierStatus(String v){carrierStatus=v;}
    public ShipmentStatus getMappedStatus(){return mappedStatus;} public void setMappedStatus(ShipmentStatus v){mappedStatus=v;}
    public String getLocation(){return location;} public void setLocation(String v){location=v;}
    public Instant getOccurredAt(){return occurredAt;} public void setOccurredAt(Instant v){occurredAt=v;}
    public String getRawPayload(){return rawPayload;} public void setRawPayload(String v){rawPayload=v;}
    public Instant getReceivedAt(){return receivedAt;} public void setReceivedAt(Instant v){receivedAt=v;}
}
