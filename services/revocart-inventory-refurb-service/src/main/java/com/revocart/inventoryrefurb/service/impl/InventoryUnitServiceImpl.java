
package com.revocart.inventoryrefurb.service.impl;

import com.revocart.inventoryrefurb.dto.request.RegisterInventoryUnitRequest;
import com.revocart.inventoryrefurb.dto.request.UpdateInventoryUnitStatusRequest;
import com.revocart.inventoryrefurb.dto.response.InventoryUnitResponse;
import com.revocart.inventoryrefurb.entity.InventoryBalance;
import com.revocart.inventoryrefurb.entity.InventoryMovement;
import com.revocart.inventoryrefurb.entity.InventoryUnit;
import com.revocart.inventoryrefurb.entity.StockMovementType;
import com.revocart.inventoryrefurb.entity.StockUnitStatus;
import com.revocart.inventoryrefurb.repository.InventoryBalanceRepository;
import com.revocart.inventoryrefurb.repository.InventoryMovementRepository;
import com.revocart.inventoryrefurb.repository.InventoryUnitRepository;
import com.revocart.inventoryrefurb.service.InventoryUnitService;

import jakarta.persistence.EntityNotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
public class InventoryUnitServiceImpl implements InventoryUnitService {

    private final InventoryUnitRepository inventoryUnitRepository;
    private final InventoryBalanceRepository inventoryBalanceRepository;
    private final InventoryMovementRepository inventoryMovementRepository;

    public InventoryUnitServiceImpl(
            InventoryUnitRepository inventoryUnitRepository,
            InventoryBalanceRepository inventoryBalanceRepository,
            InventoryMovementRepository inventoryMovementRepository) {

        this.inventoryUnitRepository = inventoryUnitRepository;
        this.inventoryBalanceRepository = inventoryBalanceRepository;
        this.inventoryMovementRepository = inventoryMovementRepository;
    }

    // Register inventory unit
    @Override
    public InventoryUnitResponse registerUnit(
            RegisterInventoryUnitRequest request) {

        boolean hasSerialNumber = request.serialNumber() != null
                && !request.serialNumber().isBlank();

        boolean hasImei = request.imei() != null
                && !request.imei().isBlank();

        if (!hasSerialNumber && !hasImei) {
            throw new IllegalArgumentException(
                    "Either serial number or IMEI must be provided"
            );
        }

        if (hasSerialNumber
                && inventoryUnitRepository.existsBySerialNumber(
                request.serialNumber().trim())) {

            throw new IllegalArgumentException(
                    "Serial number already exists"
            );
        }

        if (hasImei
                && inventoryUnitRepository.existsByImei(
                request.imei().trim())) {

            throw new IllegalArgumentException(
                    "IMEI already exists"
            );
        }

        InventoryBalance inventoryBalance =
                inventoryBalanceRepository.findById(
                        request.inventoryBalanceId()
                ).orElseThrow(() ->
                        new EntityNotFoundException(
                                "Inventory balance not found: "
                                        + request.inventoryBalanceId()
                        )
                );

        InventoryUnit inventoryUnit = new InventoryUnit();

        inventoryUnit.setInventoryBalance(inventoryBalance);

        inventoryUnit.setSerialNumber(
                hasSerialNumber ? request.serialNumber().trim() : null
        );

        inventoryUnit.setImei(
                hasImei ? request.imei().trim() : null
        );

        InventoryUnit saved =
                inventoryUnitRepository.save(inventoryUnit);

        return mapToResponse(saved);
    }

    // Get inventory unit by ID
    @Override
    @Transactional(readOnly = true)
    public InventoryUnitResponse getUnitById(Long id) {

        InventoryUnit inventoryUnit =
                inventoryUnitRepository.findById(id)
                        .orElseThrow(() ->
                                new EntityNotFoundException(
                                        "Inventory unit not found: " + id
                                )
                        );

        return mapToResponse(inventoryUnit);
    }

    // Get units by inventory balance ID
    @Override
    @Transactional(readOnly = true)
    public List<InventoryUnitResponse> getUnitsByInventoryBalanceId(
            Long inventoryBalanceId) {

        if (!inventoryBalanceRepository.existsById(inventoryBalanceId)) {
            throw new EntityNotFoundException(
                    "Inventory balance not found: " + inventoryBalanceId
            );
        }

        return inventoryUnitRepository
                .findByInventoryBalance_Id(inventoryBalanceId)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    // Get unit by serial number
    @Override
    @Transactional(readOnly = true)
    public InventoryUnitResponse getUnitBySerialNumber(
            String serialNumber) {

        InventoryUnit inventoryUnit =
                inventoryUnitRepository.findBySerialNumber(serialNumber)
                        .orElseThrow(() ->
                                new EntityNotFoundException(
                                        "Inventory unit not found for serial number: "
                                                + serialNumber
                                )
                        );

        return mapToResponse(inventoryUnit);
    }

    // Get unit by IMEI
    @Override
    @Transactional(readOnly = true)
    public InventoryUnitResponse getUnitByImei(String imei) {

        InventoryUnit inventoryUnit =
                inventoryUnitRepository.findByImei(imei)
                        .orElseThrow(() ->
                                new EntityNotFoundException(
                                        "Inventory unit not found for IMEI: "
                                                + imei
                                )
                        );

        return mapToResponse(inventoryUnit);
    }

    // Update inventory unit status
    @Override
    public InventoryUnitResponse updateUnitStatus(
            Long id,
            UpdateInventoryUnitStatusRequest request) {

        InventoryUnit inventoryUnit =
                inventoryUnitRepository.findByIdForUpdate(id)
                        .orElseThrow(() ->
                                new EntityNotFoundException(
                                        "Inventory unit not found: " + id
                                )
                        );

        StockUnitStatus currentStatus = inventoryUnit.getStatus();
        StockUnitStatus requestedStatus = request.status();

        if (requestedStatus == null) {
            throw new IllegalArgumentException(
                    "Inventory unit status is required"
            );
        }

        if (currentStatus == requestedStatus) {
            throw new IllegalArgumentException(
                    "Inventory unit already has status: " + requestedStatus
            );
        }

        // A sale must deduct one unit from aggregate inventory.
        if (currentStatus == StockUnitStatus.AVAILABLE
                && requestedStatus == StockUnitStatus.SOLD) {

            if (inventoryUnit.getInventoryBalance() == null) {
                throw new IllegalArgumentException(
                        "Inventory unit is not associated with an inventory balance"
                );
            }

            InventoryBalance balance =
                    inventoryBalanceRepository.findByIdForUpdate(
                            inventoryUnit.getInventoryBalance().getId()
                    ).orElseThrow(() ->
                            new EntityNotFoundException(
                                    "Inventory balance not found"
                            )
                    );

            if (balance.getAvailableQuantity() < 1) {
                throw new IllegalArgumentException(
                        "Insufficient available stock to sell this unit"
                );
            }

            int quantityBefore = balance.getQuantityOnHand();

            balance.setQuantityOnHand(quantityBefore - 1);

            inventoryBalanceRepository.save(balance);

            inventoryUnit.setStatus(StockUnitStatus.SOLD);

            recordMovement(
                    balance,
                    StockMovementType.STOCK_SOLD,
                    -1,
                    quantityBefore,
                    balance.getQuantityOnHand(),
                    "Inventory unit sold: " + inventoryUnit.getSerialNumber(),
                    "UNIT-SALE-" + inventoryUnit.getId()
            );

        } else {
            throw new IllegalArgumentException(
                    "Unsupported status transition from "
                            + currentStatus + " to " + requestedStatus
                            + ". Use the dedicated reservation, return, "
                            + "or refurbishment workflow."
            );
        }

        InventoryUnit updated =
                inventoryUnitRepository.save(inventoryUnit);

        return mapToResponse(updated);
    }

    // Record inventory movement
    private void recordMovement(
            InventoryBalance balance,
            StockMovementType movementType,
            int quantityChange,
            int quantityBefore,
            int quantityAfter,
            String reason,
            String referenceId) {

        InventoryMovement movement = new InventoryMovement();

        movement.setInventoryBalance(balance);
        movement.setMovementType(movementType);
        movement.setQuantityChange(quantityChange);
        movement.setQuantityBefore(quantityBefore);
        movement.setQuantityAfter(quantityAfter);
        movement.setReason(reason);
        movement.setReferenceId(referenceId);

        inventoryMovementRepository.save(movement);
    }

    // Map entity to response DTO
    private InventoryUnitResponse mapToResponse(
            InventoryUnit inventoryUnit) {

        return new InventoryUnitResponse(
                inventoryUnit.getId(),
                inventoryUnit.getInventoryBalance().getId(),
                inventoryUnit.getSerialNumber(),
                inventoryUnit.getImei(),
                inventoryUnit.getStatus(),
                inventoryUnit.getReceivedAt(),
                inventoryUnit.getCreatedAt()
        );
    }
}
