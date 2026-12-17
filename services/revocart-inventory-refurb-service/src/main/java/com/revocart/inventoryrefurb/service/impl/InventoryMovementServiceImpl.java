
package com.revocart.inventoryrefurb.service.impl;

import com.revocart.inventoryrefurb.dto.response.InventoryMovementResponse;
import com.revocart.inventoryrefurb.entity.InventoryMovement;
import com.revocart.inventoryrefurb.entity.StockMovementType;
import com.revocart.inventoryrefurb.repository.InventoryMovementRepository;
import com.revocart.inventoryrefurb.repository.InventoryBalanceRepository;
import com.revocart.inventoryrefurb.service.InventoryMovementService;

import jakarta.persistence.EntityNotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class InventoryMovementServiceImpl
        implements InventoryMovementService {

    private final InventoryMovementRepository movementRepository;
    private final InventoryBalanceRepository balanceRepository;

    public InventoryMovementServiceImpl(
            InventoryMovementRepository movementRepository,
            InventoryBalanceRepository balanceRepository) {

        this.movementRepository = movementRepository;
        this.balanceRepository = balanceRepository;
    }

    @Override
    public InventoryMovementResponse getMovementById(Long id) {

        InventoryMovement movement =
                movementRepository.findById(id)
                        .orElseThrow(() ->
                                new EntityNotFoundException(
                                        "Inventory movement not found: " + id
                                )
                        );

        return mapToResponse(movement);
    }

    @Override
    public List<InventoryMovementResponse> getAllMovements() {

        return movementRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    public List<InventoryMovementResponse>
    getMovementsByInventoryBalanceId(Long inventoryBalanceId) {

        if (!balanceRepository.existsById(inventoryBalanceId)) {
            throw new EntityNotFoundException(
                    "Inventory balance not found: " + inventoryBalanceId
            );
        }

        return movementRepository
                .findByInventoryBalance_IdOrderByCreatedAtDesc(
                        inventoryBalanceId
                )
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    public List<InventoryMovementResponse> getMovementsByType(
            StockMovementType movementType) {

        return movementRepository
                .findByMovementTypeOrderByCreatedAtDesc(movementType)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    public List<InventoryMovementResponse> getMovementsByReferenceId(
            String referenceId) {

        if (referenceId == null || referenceId.isBlank()) {
            throw new IllegalArgumentException(
                    "Reference ID must not be empty"
            );
        }

        return movementRepository
                .findByReferenceIdOrderByCreatedAtDesc(referenceId.trim())
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    public List<InventoryMovementResponse> getMovementsByBalanceAndType(
            Long inventoryBalanceId,
            StockMovementType movementType) {

        if (!balanceRepository.existsById(inventoryBalanceId)) {
            throw new EntityNotFoundException(
                    "Inventory balance not found: " + inventoryBalanceId
            );
        }

        return movementRepository
                .findByInventoryBalance_IdAndMovementTypeOrderByCreatedAtDesc(
                        inventoryBalanceId,
                        movementType
                )
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    private InventoryMovementResponse mapToResponse(
            InventoryMovement movement) {

        return new InventoryMovementResponse(
                movement.getId(),
                movement.getInventoryBalance().getId(),
                movement.getInventoryBalance().getSku(),
                movement.getMovementType(),
                movement.getQuantityChange(),
                movement.getQuantityBefore(),
                movement.getQuantityAfter(),
                movement.getReason(),
                movement.getReferenceId(),
                movement.getCreatedAt()
        );
    }
}
