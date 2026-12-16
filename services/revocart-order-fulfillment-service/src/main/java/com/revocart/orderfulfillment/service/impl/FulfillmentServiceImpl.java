package com.revocart.orderfulfillment.service.impl;

import com.revocart.orderfulfillment.dto.request.CancelItemsRequest;
import com.revocart.orderfulfillment.dto.request.CreateShipmentRequest;
import com.revocart.orderfulfillment.dto.request.UpdateShipmentRequest;
import com.revocart.orderfulfillment.dto.response.CancellationResponse;
import com.revocart.orderfulfillment.dto.response.ShipmentResponse;
import com.revocart.orderfulfillment.repository.FulfillmentRepository;
import com.revocart.orderfulfillment.service.FulfillmentService;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class FulfillmentServiceImpl implements FulfillmentService {

    private final FulfillmentRepository repository;

    public FulfillmentServiceImpl(FulfillmentRepository repository) {
        this.repository = repository;
    }

    @Override
    public ShipmentResponse createShipment(UUID actorId, UUID orderId, CreateShipmentRequest request) {
        return repository.createShipment(actorId, orderId, request);
    }

    @Override
    public ShipmentResponse updateShipment(UUID actorId, UUID shipmentId, UpdateShipmentRequest request) {
        return repository.updateShipment(actorId, shipmentId, request);
    }

    @Override
    public List<ShipmentResponse> listOwnShipments(UUID userId, UUID orderId) {
        return repository.listOwnShipments(userId, orderId);
    }

    @Override
    public List<ShipmentResponse> listAdminShipments(UUID orderId) {
        return repository.listAdminShipments(orderId);
    }

    @Override
    public CancellationResponse cancelItems(UUID actorId, String actorRole, UUID ownerFilter, UUID orderId,
                                            CancelItemsRequest request) {
        return repository.cancelItems(actorId, actorRole, ownerFilter, orderId, request);
    }

    @Override
    public CancellationResponse retryRefund(UUID actorId, UUID cancellationId) {
        return repository.retryRefund(actorId, cancellationId);
    }

    @Override
    public List<CancellationResponse> listCancellations(UUID orderId) {
        return repository.listCancellations(orderId);
    }
}
