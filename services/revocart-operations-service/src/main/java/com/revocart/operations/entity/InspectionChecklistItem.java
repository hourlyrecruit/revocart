package com.revocart.operations.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.UUID;

@Entity
@Table(name = "inspection_checklist_items", uniqueConstraints = {@UniqueConstraint(columnNames = {"checklist_id", "item_key"})})
public class InspectionChecklistItem {

    @Id
    @Column(name = "id")
    private UUID id;

    @Column(name = "item_key", nullable = false, length = 80)
    private String itemKey;

    @Column(name = "label", nullable = false, length = 250)
    private String label;

    @Column(name = "description")
    private String description;

    @Column(name = "response_type", nullable = false, length = 20)
    private String responseType;

    @Column(name = "options")
    private String options;

    @Column(name = "required", nullable = false)
    private Boolean required;

    @Column(name = "display_order", nullable = false)
    private Integer displayOrder;

    public InspectionChecklistItem() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getItemKey() { return itemKey; }
    public void setItemKey(String itemKey) { this.itemKey = itemKey; }
    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getResponseType() { return responseType; }
    public void setResponseType(String responseType) { this.responseType = responseType; }
    public String getOptions() { return options; }
    public void setOptions(String options) { this.options = options; }
    public Boolean getRequired() { return required; }
    public void setRequired(Boolean required) { this.required = required; }
    public Integer getDisplayOrder() { return displayOrder; }
    public void setDisplayOrder(Integer displayOrder) { this.displayOrder = displayOrder; }
}
