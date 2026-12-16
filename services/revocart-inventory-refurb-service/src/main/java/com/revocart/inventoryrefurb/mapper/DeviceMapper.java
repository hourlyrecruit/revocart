package com.revocart.inventoryrefurb.mapper;

import com.revocart.inventoryrefurb.dto.response.DeviceDetail;
import com.revocart.inventoryrefurb.dto.response.DeviceResponse;
import com.revocart.inventoryrefurb.dto.response.DeviceSummary;
import com.revocart.inventoryrefurb.dto.response.MovementResponse;
import com.revocart.inventoryrefurb.dto.response.QualityCheckResponse;
import com.revocart.inventoryrefurb.dto.response.RefurbishmentTaskResponse;
import com.revocart.inventoryrefurb.entity.InventoryDevice;
import com.revocart.inventoryrefurb.entity.InventoryMovement;
import com.revocart.inventoryrefurb.entity.InventoryQualityCheck;
import com.revocart.inventoryrefurb.entity.InventoryRefurbishmentTask;
import com.revocart.inventoryrefurb.entity.Warehouse;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class DeviceMapper {

    private final WarehouseMapper warehouseMapper;

    public DeviceMapper(WarehouseMapper warehouseMapper) {
        this.warehouseMapper = warehouseMapper;
    }

    public DeviceSummary toSummary(InventoryDevice device, Warehouse warehouse) {
        return new DeviceSummary(
                device.getId(),
                device.getUnitCode(),
                device.getSourceType(),
                device.getDeviceCategory(),
                device.getBrand(),
                device.getModel(),
                device.getVariant(),
                device.getImei(),
                device.getSerialNumber(),
                device.getConditionGrade(),
                device.getQualityStatus(),
                device.getRefurbishmentStatus(),
                device.getStatus(),
                device.getCatalogProductId(),
                device.getSku(),
                warehouseMapper.toRef(warehouse),
                device.getAcquisitionCost(),
                device.getCurrency(),
                device.getSellingRequestId(),
                device.getSellingRequestReference(),
                device.getCreatedAt(),
                device.getUpdatedAt()
        );
    }

    public DeviceResponse toResponse(InventoryDevice d, Warehouse warehouse) {
        return new DeviceResponse(
                d.getId(),
                d.getUnitCode(),
                d.getSourceType(),
                d.getSupplierReceiptId(),
                d.getSellingRequestId(),
                d.getSellingRequestReference(),
                d.getCustomerId(),
                d.getCustomerName(),
                d.getCustomerPhone(),
                d.getCustomerCity(),
                d.getCustomerState(),
                d.getCatalogProductId(),
                d.getSku(),
                d.getDeviceCategory(),
                d.getBrand(),
                d.getModel(),
                d.getVariant(),
                d.getStorage(),
                d.getPurchaseYear(),
                d.getImei(),
                d.getSerialNumber(),
                d.getAcquisitionCost(),
                d.getCurrency(),
                d.getConditionGrade(),
                d.getInspectionResult(),
                d.getInspectionFindings(),
                d.getInspectionTests(),
                d.getConditionChecklist(),
                d.getQualityStatus(),
                d.getRefurbishmentStatus(),
                d.getStatus(),
                warehouseMapper.toRef(warehouse),
                d.getNotes(),
                d.getCreatedBy(),
                d.getUpdatedBy(),
                d.getCreatedAt(),
                d.getUpdatedAt()
        );
    }

    public QualityCheckResponse toQualityCheckResponse(InventoryQualityCheck check) {
        return new QualityCheckResponse(
                check.getId(),
                check.getCheckType(),
                check.getResult(),
                check.getNotes(),
                check.getCheckedBy(),
                check.getCheckedAt()
        );
    }

    public RefurbishmentTaskResponse toRefurbishmentTaskResponse(InventoryRefurbishmentTask task) {
        return new RefurbishmentTaskResponse(
                task.getId(),
                task.getTaskType(),
                task.getStatus(),
                task.getAssignedTo(),
                task.getNotes(),
                task.getStartedAt(),
                task.getCompletedAt(),
                task.getCompletedBy()
        );
    }

    public MovementResponse toMovementResponse(InventoryMovement movement) {
        return new MovementResponse(
                movement.getId(),
                movement.getMovementType(),
                movement.getFromStatus(),
                movement.getToStatus(),
                movement.getFromWarehouseId(),
                movement.getToWarehouseId(),
                movement.getReferenceType(),
                movement.getReferenceId(),
                movement.getDetails(),
                movement.getActorId(),
                movement.getActorRole(),
                movement.getCreatedAt()
        );
    }

    public DeviceDetail toDetail(InventoryDevice device, Warehouse warehouse,
                                 List<InventoryQualityCheck> checks,
                                 List<InventoryRefurbishmentTask> tasks,
                                 List<InventoryMovement> movements) {
        return new DeviceDetail(
                toResponse(device, warehouse),
                checks.stream().map(this::toQualityCheckResponse).toList(),
                tasks.stream().map(this::toRefurbishmentTaskResponse).toList(),
                movements.stream().map(this::toMovementResponse).toList()
        );
    }
}
