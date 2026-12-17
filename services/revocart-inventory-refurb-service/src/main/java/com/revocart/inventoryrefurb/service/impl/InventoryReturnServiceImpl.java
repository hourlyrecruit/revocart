
package com.revocart.inventoryrefurb.service.impl;

import com.revocart.inventoryrefurb.dto.request.ProcessReturnRequest;
import com.revocart.inventoryrefurb.dto.request.ReturnInspectionRequest;
import com.revocart.inventoryrefurb.dto.response.InventoryReturnResponse;
import com.revocart.inventoryrefurb.entity.InventoryBalance;
import com.revocart.inventoryrefurb.entity.InventoryMovement;
import com.revocart.inventoryrefurb.entity.InventoryReturn;
import com.revocart.inventoryrefurb.entity.InventoryUnit;
import com.revocart.inventoryrefurb.entity.ReturnInspectionStatus;
import com.revocart.inventoryrefurb.entity.StockMovementType;
import com.revocart.inventoryrefurb.entity.StockUnitStatus;
import com.revocart.inventoryrefurb.repository.InventoryBalanceRepository;
import com.revocart.inventoryrefurb.repository.InventoryMovementRepository;
import com.revocart.inventoryrefurb.repository.InventoryReturnRepository;
import com.revocart.inventoryrefurb.repository.InventoryUnitRepository;
import com.revocart.inventoryrefurb.service.InventoryReturnService;

import jakarta.persistence.EntityNotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
@Transactional
public class InventoryReturnServiceImpl implements InventoryReturnService {

    private final InventoryReturnRepository returnRepository;
    private final InventoryUnitRepository unitRepository;
    private final InventoryBalanceRepository balanceRepository;
    private final InventoryMovementRepository movementRepository;

    public InventoryReturnServiceImpl(
            InventoryReturnRepository returnRepository,
            InventoryUnitRepository unitRepository,
            InventoryBalanceRepository balanceRepository,
            InventoryMovementRepository movementRepository) {

        this.returnRepository = returnRepository;
        this.unitRepository = unitRepository;
        this.balanceRepository = balanceRepository;
        this.movementRepository = movementRepository;
    }

    // Register a returned product
    @Override
    public InventoryReturnResponse receiveReturn(
            ProcessReturnRequest request) {

        if (request == null || request.getInventoryUnitId() == null) {
            throw new IllegalArgumentException(
                    "Inventory unit ID is required"
            );
        }

        InventoryUnit unit = unitRepository
                .findByIdForUpdate(request.getInventoryUnitId())
                .orElseThrow(() -> new EntityNotFoundException(
                        "Inventory unit not found: "
                                + request.getInventoryUnitId()
                ));

        if (unit.getStatus() != StockUnitStatus.SOLD) {
            throw new IllegalArgumentException(
                    "Only sold inventory units can be returned"
            );
        }

        // Prevent another return record for the same unit.
        if (returnRepository.existsByInventoryUnit_Id(
                request.getInventoryUnitId())) {

            throw new IllegalArgumentException(
                    "A return record already exists for this inventory unit"
            );
        }

        if (request.getReason() == null
                || request.getReason().isBlank()) {

            throw new IllegalArgumentException(
                    "Return reason is required"
            );
        }

        unit.setStatus(StockUnitStatus.UNDER_INSPECTION);

        InventoryReturn inventoryReturn = new InventoryReturn();

        inventoryReturn.setInventoryUnit(unit);
        inventoryReturn.setReason(request.getReason().trim());
        inventoryReturn.setInspectionStatus(
                ReturnInspectionStatus.PENDING
        );

        InventoryReturn savedReturn =
                returnRepository.save(inventoryReturn);

        return mapToResponse(savedReturn);
    }

    // Retrieve a return by ID
    @Override
    @Transactional(readOnly = true)
    public InventoryReturnResponse getReturnById(Long returnId) {

        InventoryReturn inventoryReturn = returnRepository
                .findById(returnId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Return record not found: " + returnId
                ));

        return mapToResponse(inventoryReturn);
    }

    // Retrieve return history for an inventory unit
    @Override
    @Transactional(readOnly = true)
    public List<InventoryReturnResponse> getReturnsByInventoryUnit(
            Long inventoryUnitId) {

        if (!unitRepository.existsById(inventoryUnitId)) {
            throw new EntityNotFoundException(
                    "Inventory unit not found: " + inventoryUnitId
            );
        }

        return returnRepository
                .findByInventoryUnit_IdOrderByReceivedAtDesc(
                        inventoryUnitId
                )
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    // Retrieve returns by inspection status
    @Override
    @Transactional(readOnly = true)
    public List<InventoryReturnResponse> getReturnsByStatus(
            ReturnInspectionStatus status) {

        if (status == null) {
            throw new IllegalArgumentException(
                    "Inspection status is required"
            );
        }

        return returnRepository
                .findByInspectionStatus(status)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    // Inspect and approve or reject a returned product
    @Override
    public InventoryReturnResponse inspectReturn(
            Long returnId,
            ReturnInspectionRequest request) {

        if (request == null || request.getApproved() == null) {
            throw new IllegalArgumentException(
                    "Approval decision is required"
            );
        }

        InventoryReturn inventoryReturn = returnRepository
                .findByIdForUpdate(returnId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Return record not found: " + returnId
                ));

        if (inventoryReturn.getInspectionStatus()
                != ReturnInspectionStatus.PENDING
                && inventoryReturn.getInspectionStatus()
                != ReturnInspectionStatus.UNDER_INSPECTION) {

            throw new IllegalArgumentException(
                    "This return has already been inspected"
            );
        }

        InventoryUnit unit = unitRepository
                .findByIdForUpdate(
                        inventoryReturn.getInventoryUnit().getId()
                )
                .orElseThrow(() -> new EntityNotFoundException(
                        "Inventory unit not found"
                ));

        if (unit.getStatus() != StockUnitStatus.UNDER_INSPECTION) {
            throw new IllegalArgumentException(
                    "Inventory unit must be under inspection"
            );
        }

        inventoryReturn.setInspectionNotes(
                request.getInspectionNotes()
        );

        inventoryReturn.setInspectedAt(Instant.now());

        if (Boolean.TRUE.equals(request.getApproved())) {
            approveReturn(inventoryReturn, unit);
        } else {
            rejectReturn(inventoryReturn, unit);
        }

        InventoryReturn updated =
                returnRepository.save(inventoryReturn);

        unitRepository.save(unit);

        return mapToResponse(updated);
    }

    // Approve return and restore stock
    private void approveReturn(
            InventoryReturn inventoryReturn,
            InventoryUnit unit) {

        if (unit.getInventoryBalance() == null) {
            throw new IllegalArgumentException(
                    "Inventory unit is not associated with an inventory balance"
            );
        }

        InventoryBalance balance = balanceRepository
                .findByIdForUpdate(
                        unit.getInventoryBalance().getId()
                )
                .orElseThrow(() -> new EntityNotFoundException(
                        "Inventory balance not found"
                ));

        int quantityBefore = balance.getQuantityOnHand();

        balance.setQuantityOnHand(quantityBefore + 1);

        unit.setStatus(StockUnitStatus.AVAILABLE);

        inventoryReturn.setInspectionStatus(
                ReturnInspectionStatus.APPROVED
        );

        balanceRepository.save(balance);

        recordMovement(
                balance,
                1,
                quantityBefore,
                balance.getQuantityOnHand(),
                "Customer return approved: "
                        + inventoryReturn.getReason(),
                "RETURN-" + inventoryReturn.getId(),
                StockMovementType.STOCK_RETURNED
        );
    }

    // Reject return
    private void rejectReturn(
            InventoryReturn inventoryReturn,
            InventoryUnit unit) {

        unit.setStatus(StockUnitStatus.DAMAGED);

        inventoryReturn.setInspectionStatus(
                ReturnInspectionStatus.REJECTED
        );

        // Rejected units are not added to sellable inventory.
    }

    // Record inventory movement
    private void recordMovement(
            InventoryBalance balance,
            int quantityChange,
            int quantityBefore,
            int quantityAfter,
            String reason,
            String referenceId,
            StockMovementType movementType) {

        InventoryMovement movement = new InventoryMovement();

        movement.setInventoryBalance(balance);
        movement.setMovementType(movementType);
        movement.setQuantityChange(quantityChange);
        movement.setQuantityBefore(quantityBefore);
        movement.setQuantityAfter(quantityAfter);
        movement.setReason(reason);
        movement.setReferenceId(referenceId);

        movementRepository.save(movement);
    }

    // Map entity to response DTO
    private InventoryReturnResponse mapToResponse(
            InventoryReturn inventoryReturn) {

        InventoryReturnResponse response =
                new InventoryReturnResponse();

        InventoryUnit unit = inventoryReturn.getInventoryUnit();

        response.setId(inventoryReturn.getId());
        response.setInventoryUnitId(unit.getId());
        response.setSerialNumber(unit.getSerialNumber());
        response.setImei(unit.getImei());
        response.setReason(inventoryReturn.getReason());

        response.setInspectionStatus(
                inventoryReturn.getInspectionStatus()
        );

        response.setInspectionNotes(
                inventoryReturn.getInspectionNotes()
        );

        response.setReceivedAt(inventoryReturn.getReceivedAt());
        response.setInspectedAt(inventoryReturn.getInspectedAt());
        response.setCreatedAt(inventoryReturn.getCreatedAt());
        response.setUpdatedAt(inventoryReturn.getUpdatedAt());

        return response;
    }
}
