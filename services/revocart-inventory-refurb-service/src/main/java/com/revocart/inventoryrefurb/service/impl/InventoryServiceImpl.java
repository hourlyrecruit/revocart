package com.revocart.inventoryrefurb.service.impl;

import com.revocart.inventoryrefurb.dto.request.AddInventoryRequest;
import com.revocart.inventoryrefurb.dto.request.AdjustInventoryRequest;
import com.revocart.inventoryrefurb.dto.response.InventoryBalanceResponse;
import com.revocart.inventoryrefurb.entity.InventoryBalance;
import com.revocart.inventoryrefurb.entity.InventoryMovement;
import com.revocart.inventoryrefurb.entity.StockMovementType;
import com.revocart.inventoryrefurb.repository.InventoryBalanceRepository;
import com.revocart.inventoryrefurb.repository.InventoryMovementRepository;
import com.revocart.inventoryrefurb.service.InventoryService;

import jakarta.persistence.EntityNotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
public class InventoryServiceImpl implements InventoryService {

    private final InventoryBalanceRepository inventoryBalanceRepository;
    private final InventoryMovementRepository movementRepository;

    public InventoryServiceImpl(
            InventoryBalanceRepository inventoryBalanceRepository,
            InventoryMovementRepository movementRepository) {

        this.inventoryBalanceRepository = inventoryBalanceRepository;
        this.movementRepository = movementRepository;
    }


    @Override
    public InventoryBalanceResponse addStock(AddInventoryRequest request) {

        InventoryBalance inventoryBalance =
                inventoryBalanceRepository
                        .findByProductLocationAndConditionForUpdate(
                                request.productId(),
                                request.locationId(),
                                request.productCondition()
                        )
                        .orElse(null);

        int quantityBefore = 0;

        if (inventoryBalance == null) {

            inventoryBalance = new InventoryBalance();

            inventoryBalance.setProductId(request.productId());
            inventoryBalance.setSku(request.sku());
            inventoryBalance.setLocationId(request.locationId());
            inventoryBalance.setProductCondition(request.productCondition());
            inventoryBalance.setQuantityOnHand(request.quantity());
            inventoryBalance.setQuantityReserved(0);

        } else {

            if (!inventoryBalance.getSku().equals(request.sku())) {
                throw new IllegalArgumentException(
                        "SKU does not match the existing inventory record"
                );
            }

            quantityBefore = inventoryBalance.getQuantityOnHand();

            int updatedQuantity = Math.addExact(
                    quantityBefore,
                    request.quantity()
            );

            inventoryBalance.setQuantityOnHand(updatedQuantity);
        }

        InventoryBalance saved =
                inventoryBalanceRepository.save(inventoryBalance);

        int quantityAfter = saved.getQuantityOnHand();

        recordMovement(
                saved,
                StockMovementType.STOCK_ADDED,
                request.quantity(),
                quantityBefore,
                quantityAfter,
                "Stock added through inventory API"
        );

        return mapToResponse(saved);
    }


    @Override
    @Transactional(readOnly = true)
    public InventoryBalanceResponse getInventoryById(Long id) {

        InventoryBalance inventoryBalance =
                inventoryBalanceRepository.findById(id)
                        .orElseThrow(() ->
                                new EntityNotFoundException(
                                        "Inventory record not found: " + id
                                )
                        );

        return mapToResponse(inventoryBalance);
    }

    @Override
    @Transactional(readOnly = true)
    public List<InventoryBalanceResponse> getInventoryByProductId(
            Long productId) {

        return inventoryBalanceRepository.findByProductId(productId)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<InventoryBalanceResponse> getInventoryBySku(String sku) {

        return inventoryBalanceRepository.findBySku(sku)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<InventoryBalanceResponse> getInventoryByLocationId(
            Long locationId) {

        return inventoryBalanceRepository.findByLocationId(locationId)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }


    @Override
    public InventoryBalanceResponse adjustStock(
            Long inventoryBalanceId,
            AdjustInventoryRequest request) {

        if (request.quantity() == 0) {
            throw new IllegalArgumentException(
                    "Adjustment quantity cannot be zero"
            );
        }

        InventoryBalance inventoryBalance =
                inventoryBalanceRepository
                        .findByIdForUpdate(inventoryBalanceId)
                        .orElseThrow(() ->
                                new EntityNotFoundException(
                                        "Inventory record not found: "
                                                + inventoryBalanceId
                                )
                        );

        int quantityBefore = inventoryBalance.getQuantityOnHand();

        int updatedQuantity = Math.addExact(
                quantityBefore,
                request.quantity()
        );

        if (updatedQuantity < 0) {
            throw new IllegalArgumentException(
                    "Insufficient stock for this adjustment"
            );
        }

        if (updatedQuantity < inventoryBalance.getQuantityReserved()) {
            throw new IllegalArgumentException(
                    "Stock cannot be reduced below reserved quantity"
            );
        }

        inventoryBalance.setQuantityOnHand(updatedQuantity);

        InventoryBalance saved =
                inventoryBalanceRepository.save(inventoryBalance);

        recordMovement(
                saved,
                StockMovementType.STOCK_ADJUSTED,
                request.quantity(),
                quantityBefore,
                updatedQuantity,
                request.reason()
        );

        return mapToResponse(saved);
    }

    private InventoryBalanceResponse mapToResponse(
            InventoryBalance inventoryBalance) {

        return new InventoryBalanceResponse(
                inventoryBalance.getId(),
                inventoryBalance.getProductId(),
                inventoryBalance.getSku(),
                inventoryBalance.getLocationId(),
                inventoryBalance.getProductCondition(),
                inventoryBalance.getQuantityOnHand(),
                inventoryBalance.getQuantityReserved(),
                inventoryBalance.getAvailableQuantity(),
                inventoryBalance.getVersion(),
                inventoryBalance.getCreatedAt(),
                inventoryBalance.getUpdatedAt()
        );
    }

    private void recordMovement(
            InventoryBalance inventoryBalance,
            StockMovementType movementType,
            Integer quantityChange,
            Integer quantityBefore,
            Integer quantityAfter,
            String reason) {

        InventoryMovement movement = new InventoryMovement();

        movement.setInventoryBalance(inventoryBalance);
        movement.setMovementType(movementType);
        movement.setQuantityChange(quantityChange);
        movement.setQuantityBefore(quantityBefore);
        movement.setQuantityAfter(quantityAfter);
        movement.setReason(reason);

        movementRepository.save(movement);
    }

}
