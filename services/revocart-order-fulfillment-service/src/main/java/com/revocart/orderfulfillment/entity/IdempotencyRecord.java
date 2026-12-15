package com.revocart.orderfulfillment.entity;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
@Entity @Table(name="idempotency_records")
public class IdempotencyRecord {
    @Id private UUID id;
    private String scope;
    @Column(name="idempotency_key") private String key;
    @Column(name="resource_id") private UUID resourceId;
    @Column(name="response_payload", columnDefinition="text") private String responsePayload;
    @Column(name="created_at", nullable=false) private Instant createdAt;
    @PrePersist void pre(){if(createdAt==null)createdAt=Instant.now();}
    public UUID getId(){return id;} public void setId(UUID v){id=v;}
    public String getScope(){return scope;} public void setScope(String v){scope=v;}
    public String getKey(){return key;} public void setKey(String v){key=v;}
    public UUID getResourceId(){return resourceId;} public void setResourceId(UUID v){resourceId=v;}
    public String getResponsePayload(){return responsePayload;} public void setResponsePayload(String v){responsePayload=v;}
    public Instant getCreatedAt(){return createdAt;}
}
