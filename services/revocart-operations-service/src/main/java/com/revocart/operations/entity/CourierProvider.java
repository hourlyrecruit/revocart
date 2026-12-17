package com.revocart.operations.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "courier_providers")
public class CourierProvider {

    @Id
    @Column(name = "id")
    private UUID id;

    @Column(name = "code", nullable = false, length = 40, unique = true)
    private String code;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "tracking_url_template")
    private String trackingUrlTemplate;

    @Column(name = "api_base_url")
    private String apiBaseUrl;

    @Column(name = "api_key_config_ref", length = 150)
    private String apiKeyConfigRef;

    @Column(name = "manual_selection_allowed", nullable = false)
    private Boolean manualSelectionAllowed;

    @Column(name = "automatic_selection", nullable = false)
    private Boolean automaticSelection;

    @Column(name = "active", nullable = false)
    private Boolean active;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public CourierProvider() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getTrackingUrlTemplate() { return trackingUrlTemplate; }
    public void setTrackingUrlTemplate(String trackingUrlTemplate) { this.trackingUrlTemplate = trackingUrlTemplate; }
    public String getApiBaseUrl() { return apiBaseUrl; }
    public void setApiBaseUrl(String apiBaseUrl) { this.apiBaseUrl = apiBaseUrl; }
    public String getApiKeyConfigRef() { return apiKeyConfigRef; }
    public void setApiKeyConfigRef(String apiKeyConfigRef) { this.apiKeyConfigRef = apiKeyConfigRef; }
    public Boolean getManualSelectionAllowed() { return manualSelectionAllowed; }
    public void setManualSelectionAllowed(Boolean manualSelectionAllowed) { this.manualSelectionAllowed = manualSelectionAllowed; }
    public Boolean getAutomaticSelection() { return automaticSelection; }
    public void setAutomaticSelection(Boolean automaticSelection) { this.automaticSelection = automaticSelection; }
    public Boolean getActive() { return active; }
    public void setActive(Boolean active) { this.active = active; }
    public UUID getCreatedBy() { return createdBy; }
    public void setCreatedBy(UUID createdBy) { this.createdBy = createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
