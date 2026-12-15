package com.revocart.orderfulfillment.entity;

import com.revocart.orderfulfillment.domain.ShipmentStatus;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity @Table(name="shipments")
public class Shipment {
    @Id private UUID id;
    @Column(name="order_id", nullable=false) private UUID orderId;
    @Column(name="return_id") private UUID returnId;
    @Column(name="shipment_direction", nullable=false) private String direction;
    @Column(name="carrier_code") private String carrierCode;
    @Column(name="tracking_number", unique=true) private String trackingNumber;
    @Column(name="awb_ref") private String awbRef;
    @Column(name="label_s3_key") private String labelS3Key;
    @Enumerated(EnumType.STRING) @Column(name="shipment_status", nullable=false) private ShipmentStatus status;
    @Column(name="created_at", nullable=false) private Instant createdAt;
    @Column(name="updated_at", nullable=false) private Instant updatedAt;
    @Version private long version;
    @OneToMany(mappedBy="shipment", cascade=CascadeType.ALL, orphanRemoval=true)
    private List<ShipmentTrackingEvent> events = new ArrayList<>();
    @PrePersist void pre(){if(createdAt==null)createdAt=Instant.now();updatedAt=Instant.now();}
    @PreUpdate void upd(){updatedAt=Instant.now();}
    public UUID getId(){return id;} public void setId(UUID v){id=v;}
    public UUID getOrderId(){return orderId;} public void setOrderId(UUID v){orderId=v;}
    public UUID getReturnId(){return returnId;} public void setReturnId(UUID v){returnId=v;}
    public String getDirection(){return direction;} public void setDirection(String v){direction=v;}
    public String getCarrierCode(){return carrierCode;} public void setCarrierCode(String v){carrierCode=v;}
    public String getTrackingNumber(){return trackingNumber;} public void setTrackingNumber(String v){trackingNumber=v;}
    public String getAwbRef(){return awbRef;} public void setAwbRef(String v){awbRef=v;}
    public String getLabelS3Key(){return labelS3Key;} public void setLabelS3Key(String v){labelS3Key=v;}
    public ShipmentStatus getStatus(){return status;} public void setStatus(ShipmentStatus v){status=v;}
    public Instant getCreatedAt(){return createdAt;} public Instant getUpdatedAt(){return updatedAt;}
    public List<ShipmentTrackingEvent> getEvents(){return events;} public void addEvent(ShipmentTrackingEvent v){events.add(v);v.setShipment(this);}
}
