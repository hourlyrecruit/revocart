package com.revocart.inventoryrefurb.scheduler;

import com.revocart.inventoryrefurb.entity.InventoryReservation;
import com.revocart.inventoryrefurb.entity.ReservationStatus;
import com.revocart.inventoryrefurb.repository.InventoryReservationRepository;
import com.revocart.inventoryrefurb.service.InventoryReservationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.time.Instant;
import java.util.List;

@Component
public class ReservationExpiryScheduler {

    private static final Logger log =
            LoggerFactory.getLogger(ReservationExpiryScheduler.class);

    private final InventoryReservationRepository reservationRepository;
    private final InventoryReservationService reservationService;

    // Constructor injection
    public ReservationExpiryScheduler(
            InventoryReservationRepository reservationRepository,
            InventoryReservationService reservationService) {

        this.reservationRepository = reservationRepository;
        this.reservationService = reservationService;
    }

    @Scheduled(
            fixedDelayString = "${revocart.inventory.reservation-expiry-interval-ms:60000}"
    )
    public void expireReservations() {

        Instant now = Instant.now();

        List<InventoryReservation> expiredReservations =
                reservationRepository.findByStatusAndExpiresAtBefore(
                        ReservationStatus.ACTIVE,
                        now
                );

        if (expiredReservations.isEmpty()) {
            return;
        }

        log.info("Found {} expired reservations", expiredReservations.size());

        for (InventoryReservation reservation : expiredReservations) {

            try {
                reservationService.expireReservation(reservation.getId());

                log.info(
                        "Expired reservation successfully. Reservation ID: {}",
                        reservation.getId()
                );

            } catch (Exception exception) {

                log.error(
                        "Failed to expire reservation ID: {}",
                        reservation.getId(),
                        exception
                );
            }
        }
    }
}