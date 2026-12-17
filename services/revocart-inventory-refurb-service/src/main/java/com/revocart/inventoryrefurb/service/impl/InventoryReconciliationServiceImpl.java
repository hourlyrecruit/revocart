
package com.revocart.inventoryrefurb.service.impl;

import com.revocart.inventoryrefurb.dto.request.InventoryReconciliationRequest;
import com.revocart.inventoryrefurb.dto.response.InventoryReconciliationResponse;
import com.revocart.inventoryrefurb.entity.InventoryBalance;
import com.revocart.inventoryrefurb.entity.InventoryMovement;
import com.revocart.inventoryrefurb.entity.InventoryReconciliation;
import com.revocart.inventoryrefurb.entity.StockMovementType;
import com.revocart.inventoryrefurb.repository.InventoryBalanceRepository;
import com.revocart.inventoryrefurb.repository.InventoryMovementRepository;
import com.revocart.inventoryrefurb.repository.InventoryReconciliationRepository;
import com.revocart.inventoryrefurb.service.InventoryReconciliationService;

import jakarta.persistence.EntityNotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
@Transactional
public class InventoryReconciliationServiceImpl
        implements InventoryReconciliationService {

    private final InventoryReconciliationRepository reconciliationRepository;
    private final InventoryBalanceRepository balanceRepository;
    private final InventoryMovementRepository movementRepository;

    public InventoryReconciliationServiceImpl(
            InventoryReconciliationRepository reconciliationRepository,
            InventoryBalanceRepository balanceRepository,
            InventoryMovementRepository movementRepository) {

        this.reconciliationRepository = reconciliationRepository;
        this.balanceRepository = balanceRepository;
        this.movementRepository = movementRepository;
    }

    @Override
    public InventoryReconciliationResponse reconcileInventory(
            InventoryReconciliationRequest request) {

        if (request == null
                || request.getInventoryBalanceId() == null
                || request.getPhysicalQuantity() == null) {
            throw new IllegalArgumentException(
                    "Inventory balance ID and physical quantity are required"
            );
        }

        if (request.getPhysicalQuantity() < 0) {
            throw new IllegalArgumentException(
                    "Physical quantity cannot be negative"
            );
        }

        InventoryBalance balance = balanceRepository
                .findByIdForUpdate(request.getInventoryBalanceId())
                .orElseThrow(() -> new EntityNotFoundException(
                        "Inventory balance not found: "
                                + request.getInventoryBalanceId()
                ));

        int systemQuantity = balance.getQuantityOnHand();
        int physicalQuantity = request.getPhysicalQuantity();
        int discrepancy = physicalQuantity - systemQuantity;

        if (physicalQuantity < balance.getQuantityReserved()) {
            throw new IllegalArgumentException(
                    "Physical quantity cannot be less than reserved quantity"
            );
        }

        // Update inventory only when a discrepancy exists.
        if (discrepancy != 0) {

            balance.setQuantityOnHand(physicalQuantity);
            balanceRepository.save(balance);

            InventoryMovement movement = new InventoryMovement();

            movement.setInventoryBalance(balance);
            movement.setMovementType(StockMovementType.STOCK_ADJUSTED);
            movement.setQuantityChange(discrepancy);
            movement.setQuantityBefore(systemQuantity);
            movement.setQuantityAfter(physicalQuantity);
            movement.setReason(
                    request.getReason() != null
                            ? request.getReason()
                            : "Inventory reconciliation"
            );
            movement.setReferenceId(
                    "RECONCILIATION-" + balance.getId()
                            + "-" + Instant.now().toEpochMilli()
            );

            movementRepository.save(movement);
        }

        // Store reconciliation history.
        InventoryReconciliation reconciliation =
                new InventoryReconciliation();

        reconciliation.setInventoryBalance(balance);
        reconciliation.setSystemQuantity(systemQuantity);
        reconciliation.setPhysicalQuantity(physicalQuantity);
        reconciliation.setDiscrepancy(discrepancy);
        reconciliation.setReason(request.getReason());
        reconciliation.setReconciledAt(Instant.now());

        InventoryReconciliation saved =
                reconciliationRepository.save(reconciliation);

        return mapToResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public InventoryReconciliationResponse getReconciliationById(Long id) {

        InventoryReconciliation reconciliation =
                reconciliationRepository.findById(id)
                        .orElseThrow(() -> new EntityNotFoundException(
                                "Reconciliation record not found: " + id
                        ));

        return mapToResponse(reconciliation);
    }

    @Override
    @Transactional(readOnly = true)
    public List<InventoryReconciliationResponse> getReconciliationHistory(
            Long inventoryBalanceId) {

        if (!balanceRepository.existsById(inventoryBalanceId)) {
            throw new EntityNotFoundException(
                    "Inventory balance not found: " + inventoryBalanceId
            );
        }

        return reconciliationRepository
                .findByInventoryBalance_IdOrderByReconciledAtDesc(
                        inventoryBalanceId
                )
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<InventoryReconciliationResponse> getAllReconciliations() {

        return reconciliationRepository
                .findAllByOrderByReconciledAtDesc()
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    private InventoryReconciliationResponse mapToResponse(
            InventoryReconciliation reconciliation) {

        InventoryBalance balance =
                reconciliation.getInventoryBalance();

        InventoryReconciliationResponse response =
                new InventoryReconciliationResponse();

        response.setId(reconciliation.getId());
        response.setInventoryBalanceId(balance.getId());
        response.setProductId(balance.getProductId());
        response.setSku(balance.getSku());
        response.setLocationId(balance.getLocationId());

        response.setSystemQuantity(
                reconciliation.getSystemQuantity()
        );

        response.setPhysicalQuantity(
                reconciliation.getPhysicalQuantity()
        );

        response.setDiscrepancy(
                reconciliation.getDiscrepancy()
        );

        response.setReason(reconciliation.getReason());
        response.setReconciledBy(reconciliation.getReconciledBy());
        response.setReconciledAt(reconciliation.getReconciledAt());

        return response;
    }
}
