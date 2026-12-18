package com.revocart.operations.service.impl;

import com.revocart.operations.dto.request.RepairBookingRequest;
import com.revocart.operations.dto.response.RepairBookingResponse;
import com.revocart.operations.entity.RepairBooking;
import com.revocart.operations.exception.ApiException;
import com.revocart.operations.service.RepairService;

import jakarta.persistence.EntityManager;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class RepairServiceImpl implements RepairService {

    private static final Map<String, BigDecimal> ESTIMATES = Map.of(
            "Screen / Display", new BigDecimal("1499"),
            "Battery / Charging", new BigDecimal("899"),
            "Audio / Connectivity", new BigDecimal("599"),
            "Software / Performance", new BigDecimal("499"),
            "Other / Diagnosis", new BigDecimal("299")
    );

    private final EntityManager em;

    public RepairServiceImpl(EntityManager em) {
        this.em = em;
    }

    @Override
    @Transactional
    public RepairBookingResponse book(UUID userId, RepairBookingRequest request) {
        if (request == null || request.device() == null || request.device().isBlank()
                || request.issue() == null || !ESTIMATES.containsKey(request.issue())
                || request.date() == null || request.slot() == null || request.slot().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "REPAIR_INVALID", "Fill all repair booking details.");
        }
        Instant now = Instant.now();
        RepairBooking b = new RepairBooking();
        b.setId(UUID.randomUUID());
        b.setUserId(userId);
        b.setDevice(request.device().trim());
        b.setIssue(request.issue());
        b.setStoreId(request.storeId());
        b.setBookingDate(request.date());
        b.setTimeSlot(request.slot());
        b.setNotes(request.notes());
        b.setEstimate(ESTIMATES.get(request.issue()));
        b.setStatus("REQUESTED");
        b.setCreatedAt(now);
        b.setUpdatedAt(now);
        em.persist(b);
        return toResponse(b);
    }

    @Override
    @Transactional(readOnly = true)
    public List<RepairBookingResponse> listMine(UUID userId) {
        return em.createQuery(
                        "SELECT b FROM RepairBooking b WHERE b.userId = :uid ORDER BY b.createdAt DESC",
                        RepairBooking.class)
                .setParameter("uid", userId)
                .getResultList()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<RepairBookingResponse> listAll() {
        return em.createQuery(
                        "SELECT b FROM RepairBooking b ORDER BY b.createdAt DESC",
                        RepairBooking.class)
                .getResultList()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    private static final java.util.Set<String> ALLOWED_STATUSES = java.util.Set.of(
            "REQUESTED", "CONFIRMED", "UNDER_DIAGNOSIS", "AWAITING_CUSTOMER_APPROVAL",
            "REPAIR_IN_PROGRESS", "QUALITY_CHECK", "COMPLETED", "CANCELLED");

    @Override
    @Transactional
    public RepairBookingResponse updateStatus(UUID id, String status) {
        if (status == null || !ALLOWED_STATUSES.contains(status)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "REPAIR_INVALID_STATUS", "Unsupported repair status.");
        }
        RepairBooking b = em.find(RepairBooking.class, id);
        if (b == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "REPAIR_NOT_FOUND", "Booking not found.");
        }
        b.setStatus(status);
        b.setUpdatedAt(Instant.now());
        return toResponse(b);
    }

    @Override
    @Transactional
    public RepairBookingResponse estimate(UUID userId, UUID id, boolean approved) {
        RepairBooking b = em.find(RepairBooking.class, id);
        if (b == null || !b.getUserId().equals(userId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "REPAIR_NOT_FOUND", "Booking not found.");
        }
        if (!"AWAITING_CUSTOMER_APPROVAL".equals(b.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "REPAIR_ESTIMATE_UNAVAILABLE", "This estimate is not available for your approval.");
        }
        b.setStatus(approved ? "REPAIR_IN_PROGRESS" : "CANCELLED");
        b.setUpdatedAt(Instant.now());
        return toResponse(b);
    }

    private RepairBookingResponse toResponse(RepairBooking b) {
        return new RepairBookingResponse(b.getId(), b.getDevice(), b.getIssue(), b.getEstimate(), b.getStatus(), b.getBookingDate(), b.getTimeSlot());
    }
}