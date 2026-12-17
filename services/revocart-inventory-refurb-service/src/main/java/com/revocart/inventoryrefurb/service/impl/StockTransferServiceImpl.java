package com.revocart.inventoryrefurb.service.impl;

import com.revocart.inventoryrefurb.dto.request.StockTransferRequest;
import com.revocart.inventoryrefurb.dto.response.StockTransferResponse;
import com.revocart.inventoryrefurb.entity.InventoryBalance;
import com.revocart.inventoryrefurb.entity.InventoryMovement;
import com.revocart.inventoryrefurb.entity.StockMovementType;
import com.revocart.inventoryrefurb.repository.InventoryBalanceRepository;
import com.revocart.inventoryrefurb.repository.InventoryMovementRepository;
import com.revocart.inventoryrefurb.service.StockTransferService;

import jakarta.persistence.EntityNotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class StockTransferServiceImpl implements StockTransferService {

    private final InventoryBalanceRepository balanceRepository;
    private final InventoryMovementRepository movementRepository;

    public StockTransferServiceImpl(
            InventoryBalanceRepository balanceRepository,
            InventoryMovementRepository movementRepository) {

        this.balanceRepository = balanceRepository;
        this.movementRepository = movementRepository;
    }

    @Override
    @Transactional
    public StockTransferResponse transferStock(StockTransferRequest request) {

        // 1. Validate source and destination
        if (request.getSourceBalanceId()
                .equals(request.getDestinationBalanceId())) {

            throw new IllegalArgumentException(
                    "Source and destination inventory must be different"
            );
        }

        // 2. Lock both inventory balances
        List<Long> balanceIds = List.of(
                request.getSourceBalanceId(),
                request.getDestinationBalanceId()
        );

        List<InventoryBalance> balances =
                balanceRepository.findAllByIdsForUpdate(balanceIds);

        if (balances.size() != 2) {
            throw new EntityNotFoundException(
                    "Source or destination inventory balance not found"
            );
        }

        // 3. Identify source and destination
        InventoryBalance source = balances.stream()
                .filter(balance -> balance.getId()
                        .equals(request.getSourceBalanceId()))
                .findFirst()
                .orElseThrow(() -> new EntityNotFoundException(
                        "Source inventory balance not found"
                ));

        InventoryBalance destination = balances.stream()
                .filter(balance -> balance.getId()
                        .equals(request.getDestinationBalanceId()))
                .findFirst()
                .orElseThrow(() -> new EntityNotFoundException(
                        "Destination inventory balance not found"
                ));

        // 4. Validate product and condition
        if (!source.getProductId().equals(destination.getProductId())) {
            throw new IllegalArgumentException(
                    "Cannot transfer stock between different products"
            );
        }

        if (source.getProductCondition()
                != destination.getProductCondition()) {

            throw new IllegalArgumentException(
                    "Cannot transfer stock between different product conditions"
            );
        }

        // 5. Validate available quantity
        int quantity = request.getQuantity();

        if (quantity <= 0) {
            throw new IllegalArgumentException(
                    "Transfer quantity must be greater than zero"
            );
        }

        if (source.getAvailableQuantity() < quantity) {
            throw new IllegalArgumentException(
                    "Insufficient available stock in source location"
            );
        }

        // 6. Capture quantities before transfer
        int sourceBefore = source.getQuantityOnHand();
        int destinationBefore = destination.getQuantityOnHand();

        // 7. Update inventory balances
        source.setQuantityOnHand(sourceBefore - quantity);

        destination.setQuantityOnHand(destinationBefore + quantity);

        balanceRepository.save(source);
        balanceRepository.save(destination);

        // 8. Generate transfer reference
        String transferReference = "TRF-" + UUID.randomUUID();

        // 9. Record source movement
        recordMovement(
                source,
                -quantity,
                sourceBefore,
                source.getQuantityOnHand(),
                request.getReason(),
                transferReference
        );

        // 10. Record destination movement
        recordMovement(
                destination,
                quantity,
                destinationBefore,
                destination.getQuantityOnHand(),
                request.getReason(),
                transferReference
        );

        // 11. Prepare response
        StockTransferResponse response = new StockTransferResponse();

        response.setTransferReference(transferReference);
        response.setSourceBalanceId(source.getId());
        response.setDestinationBalanceId(destination.getId());
        response.setSourceLocationId(source.getLocationId());
        response.setDestinationLocationId(destination.getLocationId());
        response.setQuantity(quantity);
        response.setStatus("COMPLETED");
        response.setTransferredAt(Instant.now());

        return response;
    }

    private void recordMovement(
            InventoryBalance balance,
            int quantityChange,
            int quantityBefore,
            int quantityAfter,
            String reason,
            String referenceId) {

        InventoryMovement movement = new InventoryMovement();

        movement.setInventoryBalance(balance);
        movement.setMovementType(StockMovementType.STOCK_TRANSFERRED);
        movement.setQuantityChange(quantityChange);
        movement.setQuantityBefore(quantityBefore);
        movement.setQuantityAfter(quantityAfter);
        movement.setReason(reason);
        movement.setReferenceId(referenceId);

        movementRepository.save(movement);
    }
}