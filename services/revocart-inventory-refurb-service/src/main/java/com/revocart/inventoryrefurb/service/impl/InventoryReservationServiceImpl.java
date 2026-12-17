
package com.revocart.inventoryrefurb.service.impl;

import com.revocart.inventoryrefurb.dto.request.CreateInventoryReservationRequest;
import com.revocart.inventoryrefurb.dto.response.InventoryReservationResponse;
import com.revocart.inventoryrefurb.entity.InventoryBalance;
import com.revocart.inventoryrefurb.entity.InventoryMovement;
import com.revocart.inventoryrefurb.entity.InventoryReservation;
import com.revocart.inventoryrefurb.entity.ReservationStatus;
import com.revocart.inventoryrefurb.entity.StockMovementType;
import com.revocart.inventoryrefurb.repository.InventoryBalanceRepository;
import com.revocart.inventoryrefurb.repository.InventoryMovementRepository;
import com.revocart.inventoryrefurb.repository.InventoryReservationRepository;
import com.revocart.inventoryrefurb.service.InventoryReservationService;

import jakarta.persistence.EntityNotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
@Transactional
public class InventoryReservationServiceImpl
        implements InventoryReservationService {

    private final InventoryBalanceRepository balanceRepository;
    private final InventoryReservationRepository reservationRepository;
    private final InventoryMovementRepository movementRepository;

    public InventoryReservationServiceImpl(
            InventoryBalanceRepository balanceRepository,
            InventoryReservationRepository reservationRepository,
            InventoryMovementRepository movementRepository) {

        this.balanceRepository = balanceRepository;
        this.reservationRepository = reservationRepository;
        this.movementRepository = movementRepository;
    }

    @Override
    public InventoryReservationResponse reserveStock(
            CreateInventoryReservationRequest request) {

        if (request.expiresAt() != null
                && !request.expiresAt().isAfter(Instant.now())) {
            throw new IllegalArgumentException(
                    "Reservation expiry must be a future timestamp"
            );
        }

        InventoryBalance balance =
                balanceRepository.findByIdForUpdate(
                        request.inventoryBalanceId()
                ).orElseThrow(() ->
                        new EntityNotFoundException(
                                "Inventory balance not found: "
                                        + request.inventoryBalanceId()
                        )
                );

        int availableQuantity = balance.getAvailableQuantity();

        if (availableQuantity < request.quantity()) {
            throw new IllegalArgumentException(
                    "Insufficient available stock. Available quantity: "
                            + availableQuantity
            );
        }

        balance.setQuantityReserved(
                balance.getQuantityReserved() + request.quantity()
        );

        balanceRepository.save(balance);

        InventoryReservation reservation = new InventoryReservation();

        reservation.setInventoryBalance(balance);
        reservation.setOrderId(request.orderId());
        reservation.setQuantity(request.quantity());
        reservation.setStatus(ReservationStatus.ACTIVE);
        reservation.setExpiresAt(request.expiresAt());

        InventoryReservation saved =
                reservationRepository.save(reservation);

        recordMovement(
                balance,
                StockMovementType.STOCK_RESERVED,
                0,
                balance.getQuantityOnHand(),
                balance.getQuantityOnHand(),
                "Reserved " + request.quantity()
                        + " units for order " + request.orderId()
        );

        return mapToResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public InventoryReservationResponse getReservationById(Long id) {

        InventoryReservation reservation =
                reservationRepository.findById(id)
                        .orElseThrow(() ->
                                new EntityNotFoundException(
                                        "Reservation not found: " + id
                                )
                        );

        return mapToResponse(reservation);
    }

    @Override
    @Transactional(readOnly = true)
    public List<InventoryReservationResponse> getReservationsByOrderId(
            Long orderId) {

        return reservationRepository.findByOrderId(orderId)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    public InventoryReservationResponse confirmReservation(Long id) {

        InventoryReservation reservation = findReservationForUpdate(id);

        validateActiveReservation(reservation);

        if (isExpired(reservation)) {
            releaseBalanceQuantity(reservation);

            reservation.setStatus(ReservationStatus.EXPIRED);

            recordMovement(
                    reservation.getInventoryBalance(),
                    StockMovementType.RESERVATION_RELEASED,
                    0,
                    reservation.getInventoryBalance().getQuantityOnHand(),
                    reservation.getInventoryBalance().getQuantityOnHand(),
                    "Expired reservation " + reservation.getId()
            );

            return mapToResponse(reservation);
        }

        InventoryBalance balance =
                balanceRepository.findByIdForUpdate(
                        reservation.getInventoryBalance().getId()
                ).orElseThrow(() ->
                        new EntityNotFoundException(
                                "Inventory balance not found"
                        )
                );

        int quantityBefore = balance.getQuantityOnHand();

        balance.setQuantityOnHand(
                quantityBefore - reservation.getQuantity()
        );

        balance.setQuantityReserved(
                balance.getQuantityReserved() - reservation.getQuantity()
        );

        balanceRepository.save(balance);

        reservation.setStatus(ReservationStatus.CONFIRMED);

        recordMovement(
                balance,
                StockMovementType.STOCK_SOLD,
                -reservation.getQuantity(),
                quantityBefore,
                balance.getQuantityOnHand(),
                "Reservation confirmed for order "
                        + reservation.getOrderId()
        );

        return mapToResponse(reservation);
    }

    @Override
    public InventoryReservationResponse releaseReservation(Long id) {

        InventoryReservation reservation = findReservationForUpdate(id);

        validateActiveReservation(reservation);

        releaseBalanceQuantity(reservation);

        reservation.setStatus(ReservationStatus.RELEASED);

        InventoryBalance balance = reservation.getInventoryBalance();

        recordMovement(
                balance,
                StockMovementType.RESERVATION_RELEASED,
                0,
                balance.getQuantityOnHand(),
                balance.getQuantityOnHand(),
                "Reservation released for order "
                        + reservation.getOrderId()
        );

        return mapToResponse(reservation);
    }

    @Override
    public InventoryReservationResponse expireReservation(Long id) {

        InventoryReservation reservation = findReservationForUpdate(id);

        validateActiveReservation(reservation);

        if (!isExpired(reservation)) {
            throw new IllegalArgumentException(
                    "Reservation has not expired yet"
            );
        }

        releaseBalanceQuantity(reservation);

        reservation.setStatus(ReservationStatus.EXPIRED);

        InventoryBalance balance = reservation.getInventoryBalance();

        recordMovement(
                balance,
                StockMovementType.RESERVATION_RELEASED,
                0,
                balance.getQuantityOnHand(),
                balance.getQuantityOnHand(),
                "Reservation expired for order "
                        + reservation.getOrderId()
        );

        return mapToResponse(reservation);
    }

    private InventoryReservation findReservationForUpdate(Long id) {

        return reservationRepository.findByIdForUpdate(id)
                .orElseThrow(() ->
                        new EntityNotFoundException(
                                "Reservation not found: " + id
                        )
                );
    }

    private void validateActiveReservation(
            InventoryReservation reservation) {

        if (reservation.getStatus() != ReservationStatus.ACTIVE) {
            throw new IllegalArgumentException(
                    "Only active reservations can be confirmed, released "
                            + "or expired"
            );
        }
    }

    private boolean isExpired(InventoryReservation reservation) {

        return reservation.getExpiresAt() != null
                && !reservation.getExpiresAt().isAfter(Instant.now());
    }

    private void releaseBalanceQuantity(
            InventoryReservation reservation) {

        InventoryBalance balance =
                balanceRepository.findByIdForUpdate(
                        reservation.getInventoryBalance().getId()
                ).orElseThrow(() ->
                        new EntityNotFoundException(
                                "Inventory balance not found"
                        )
                );

        int updatedReservedQuantity =
                balance.getQuantityReserved() - reservation.getQuantity();

        if (updatedReservedQuantity < 0) {
            throw new IllegalStateException(
                    "Reserved inventory quantity is inconsistent"
            );
        }

        balance.setQuantityReserved(updatedReservedQuantity);

        balanceRepository.save(balance);
    }

    private void recordMovement(
            InventoryBalance balance,
            StockMovementType movementType,
            Integer quantityChange,
            Integer quantityBefore,
            Integer quantityAfter,
            String reason) {

        InventoryMovement movement = new InventoryMovement();

        movement.setInventoryBalance(balance);
        movement.setMovementType(movementType);
        movement.setQuantityChange(quantityChange);
        movement.setQuantityBefore(quantityBefore);
        movement.setQuantityAfter(quantityAfter);
        movement.setReason(reason);

        movementRepository.save(movement);
    }

    private InventoryReservationResponse mapToResponse(
            InventoryReservation reservation) {

        return new InventoryReservationResponse(
                reservation.getId(),
                reservation.getInventoryBalance().getId(),
                reservation.getInventoryBalance().getSku(),
                reservation.getOrderId(),
                reservation.getQuantity(),
                reservation.getStatus(),
                reservation.getExpiresAt(),
                reservation.getCreatedAt(),
                reservation.getUpdatedAt()
        );
    }
}
