package com.revocart.inventoryrefurb.service;

import com.revocart.inventoryrefurb.dto.request.ProductConfigRequest;
import com.revocart.inventoryrefurb.dto.request.QuantityReceiptRequest;
import com.revocart.inventoryrefurb.dto.request.ReservationRequest;
import com.revocart.inventoryrefurb.dto.request.StockAdjustmentRequest;
import com.revocart.inventoryrefurb.dto.request.StockTransferRequest;
import com.revocart.inventoryrefurb.dto.request.ThresholdRequest;
import com.revocart.inventoryrefurb.dto.response.AvailabilityResponse;
import com.revocart.inventoryrefurb.dto.response.ProductConfigResponse;
import com.revocart.inventoryrefurb.dto.response.QuantityReceiptResponse;
import com.revocart.inventoryrefurb.dto.response.ReservationResponse;
import com.revocart.inventoryrefurb.dto.response.StockItemResponse;
import com.revocart.inventoryrefurb.dto.response.StockTransferResponse;

import java.util.List;
import java.util.UUID;

/**
 * Authoritative stock, location, reservation, transfer and low-stock operations for Module 04.
 *
 * <p>Module 04 is the single source of truth for inventory availability (OD-08). The service
 * supports both serialized units ({@code inventory_devices}) and quantity stock
 * ({@code inventory_stock_items}). Catalog only owns product master data.</p>
 */
public interface InventoryStockService {

    AvailabilityResponse availability(UUID catalogProductId, UUID storeId);

    List<AvailabilityResponse> availabilityFor(List<UUID> productIds, UUID storeId);

    ReservationResponse reserve(ReservationRequest request);

    ReservationResponse getReservation(String reservationReference);

    ReservationResponse releaseReservation(String reservationReference, String reason, UUID actorId);

    ReservationResponse commitReservation(String reservationReference, String reason, UUID actorId);

    int expireOverdueReservations();

    QuantityReceiptResponse receiveQuantityStock(UUID actorId, QuantityReceiptRequest request);

    StockItemResponse adjustQuantityStock(UUID actorId, StockAdjustmentRequest request);

    StockTransferResponse transferQuantityStock(UUID actorId, StockTransferRequest request);

    ProductConfigResponse configureProduct(UUID catalogProductId, ProductConfigRequest request);

    StockItemResponse updateStockThreshold(UUID actorId, ThresholdRequest request);

    List<StockItemResponse> listStock(UUID catalogProductId, UUID warehouseId, UUID storeId);

    List<StockItemResponse> lowStock(UUID storeId);

    ProductConfigResponse getProductConfig(UUID catalogProductId);
}
