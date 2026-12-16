package com.revocart.inventoryrefurb.service;

import com.revocart.inventoryrefurb.dto.request.AcquiredDeviceIntakeRequest;
import com.revocart.inventoryrefurb.dto.request.ApproveRequest;
import com.revocart.inventoryrefurb.dto.request.InspectionRequest;
import com.revocart.inventoryrefurb.dto.request.MoveRequest;
import com.revocart.inventoryrefurb.dto.request.QualityCheckRequest;
import com.revocart.inventoryrefurb.dto.request.RefurbishmentCompleteRequest;
import com.revocart.inventoryrefurb.dto.request.RefurbishmentStartRequest;
import com.revocart.inventoryrefurb.dto.request.ScrapRequest;
import com.revocart.inventoryrefurb.dto.request.SupplierStockRequest;
import com.revocart.inventoryrefurb.dto.request.WarehouseRequest;
import com.revocart.inventoryrefurb.dto.response.DeviceDetail;
import com.revocart.inventoryrefurb.dto.response.DeviceSummary;
import com.revocart.inventoryrefurb.dto.response.InventoryStatsResponse;
import com.revocart.inventoryrefurb.dto.response.PageResponse;
import com.revocart.inventoryrefurb.dto.response.SupplierReceiptResponse;
import com.revocart.inventoryrefurb.dto.response.WarehouseResponse;

import java.util.List;
import java.util.UUID;

/**
 * Serialized inventory lifecycle: locations, supplier stock receipts, acquired device intake,
 * inspection, quality checks, refurbishment, approval, scrap, moves and inventory statistics.
 */
public interface InventoryService {

    PageResponse<DeviceSummary> listDevices(String status, String sourceType, String conditionGrade,
                                            UUID warehouseId, UUID catalogProductId, String query,
                                            int page, int size);

    DeviceDetail getDevice(UUID id);

    DeviceDetail getBySellingRequestIdInternal(UUID sellingRequestId);

    List<WarehouseResponse> listWarehouses();

    InventoryStatsResponse stats();

    WarehouseResponse createWarehouse(WarehouseRequest request);

    WarehouseResponse mapStoreLocation(UUID warehouseId, UUID storeId);

    WarehouseResponse getWarehouse(UUID id);

    SupplierReceiptResponse createSupplierStock(UUID actorId, SupplierStockRequest request);

    DeviceDetail intakeAcquiredDeviceInternal(AcquiredDeviceIntakeRequest request);

    DeviceDetail inspectDevice(UUID actorId, UUID deviceId, InspectionRequest request);

    DeviceDetail recordQualityCheck(UUID actorId, UUID deviceId, QualityCheckRequest request);

    DeviceDetail startRefurbishment(UUID actorId, UUID deviceId, RefurbishmentStartRequest request);

    DeviceDetail completeRefurbishment(UUID actorId, UUID deviceId, RefurbishmentCompleteRequest request);

    DeviceDetail approveForAvailability(UUID actorId, UUID deviceId, ApproveRequest request);

    DeviceDetail scrapDevice(UUID actorId, UUID deviceId, ScrapRequest request);

    DeviceDetail moveDevice(UUID actorId, UUID deviceId, MoveRequest request);
}
