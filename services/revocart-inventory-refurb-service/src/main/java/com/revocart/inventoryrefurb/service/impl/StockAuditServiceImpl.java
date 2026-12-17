
package com.revocart.inventoryrefurb.service.impl;

import com.revocart.inventoryrefurb.dto.response.StockAuditResponse;
import com.revocart.inventoryrefurb.entity.InventoryMovement;
import com.revocart.inventoryrefurb.entity.StockMovementType;
import com.revocart.inventoryrefurb.repository.InventoryMovementRepository;
import com.revocart.inventoryrefurb.service.StockAuditService;

import jakarta.persistence.EntityNotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class StockAuditServiceImpl implements StockAuditService {

    private final InventoryMovementRepository movementRepository;

    public StockAuditServiceImpl(
            InventoryMovementRepository movementRepository) {
        this.movementRepository = movementRepository;
    }

    @Override
    public List<StockAuditResponse> getAllStockAudits() {
        return movementRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    public StockAuditResponse getStockAuditById(Long movementId) {
        InventoryMovement movement = movementRepository.findById(movementId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Stock audit record not found: " + movementId
                ));

        return mapToResponse(movement);
    }

    @Override
    public List<StockAuditResponse> getAuditHistoryByBalance(Long balanceId) {
        return movementRepository
                .findByInventoryBalance_IdOrderByCreatedAtDesc(balanceId)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    public List<StockAuditResponse> getAuditHistoryBySku(String sku) {
        if (sku == null || sku.isBlank()) {
            throw new IllegalArgumentException("SKU is required");
        }

        return movementRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .filter(m -> m.getInventoryBalance().getSku()
                        .equalsIgnoreCase(sku.trim()))
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    public List<StockAuditResponse> getAuditHistoryByMovementType(
            StockMovementType movementType) {

        return movementRepository
                .findByMovementTypeOrderByCreatedAtDesc(movementType)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    public List<StockAuditResponse> getAuditHistoryByReferenceId(
            String referenceId) {

        return movementRepository
                .findByReferenceIdOrderByCreatedAtDesc(referenceId)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    private StockAuditResponse mapToResponse(InventoryMovement movement) {

        StockAuditResponse response = new StockAuditResponse();

        response.setMovementId(movement.getId());
        response.setInventoryBalanceId(
                movement.getInventoryBalance().getId());
        response.setSku(movement.getInventoryBalance().getSku());
        response.setMovementType(movement.getMovementType());
        response.setQuantityChange(movement.getQuantityChange());
        response.setQuantityBefore(movement.getQuantityBefore());
        response.setQuantityAfter(movement.getQuantityAfter());
        response.setReason(movement.getReason());
        response.setReferenceId(movement.getReferenceId());
        response.setCreatedAt(movement.getCreatedAt());

        return response;
    }
}
