package com.revocart.orderfulfillment.service;

import com.revocart.orderfulfillment.dto.request.CancelItemsRequest;
import com.revocart.orderfulfillment.dto.request.CreateShipmentRequest;
import com.revocart.orderfulfillment.dto.request.UpdateShipmentRequest;
import com.revocart.orderfulfillment.dto.response.CancellationResponse;
import com.revocart.orderfulfillment.dto.response.ShipmentResponse;

import java.util.List;
import java.util.UUID;

public interface FulfillmentService {

    ShipmentResponse createShipment(UUID actorId, UUID orderId, CreateShipmentRequest request);

    ShipmentResponse updateShipment(UUID actorId, UUID shipmentId, UpdateShipmentRequest request);

    List<ShipmentResponse> listOwnShipments(UUID userId, UUID orderId);

    List<ShipmentResponse> listAdminShipments(UUID orderId);

    CancellationResponse cancelItems(UUID actorId, String actorRole, UUID ownerFilter, UUID orderId,
                                    CancelItemsRequest request);

    CancellationResponse retryRefund(UUID actorId, UUID cancellationId);

    List<CancellationResponse> listCancellations(UUID orderId);
}
