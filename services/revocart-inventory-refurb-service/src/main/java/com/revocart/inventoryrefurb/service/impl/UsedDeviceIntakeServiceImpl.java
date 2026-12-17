
package com.revocart.inventoryrefurb.service.impl;

import com.revocart.inventoryrefurb.dto.request.CreateUsedDeviceIntakeRequest;
import com.revocart.inventoryrefurb.dto.request.InspectUsedDeviceIntakeRequest;
import com.revocart.inventoryrefurb.dto.response.UsedDeviceIntakeResponse;

import com.revocart.inventoryrefurb.entity.UsedDeviceCondition;
import com.revocart.inventoryrefurb.entity.UsedDeviceIntake;
import com.revocart.inventoryrefurb.entity.UsedDeviceIntakeStatus;
import com.revocart.inventoryrefurb.entity.UsedDeviceSourceType;

import com.revocart.inventoryrefurb.repository.InventoryUnitRepository;
import com.revocart.inventoryrefurb.repository.UsedDeviceIntakeRepository;

import com.revocart.inventoryrefurb.service.UsedDeviceIntakeService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

@Service
@Transactional
public class UsedDeviceIntakeServiceImpl
        implements UsedDeviceIntakeService {

    private static final Logger log =
            LoggerFactory.getLogger(UsedDeviceIntakeServiceImpl.class);

    private final UsedDeviceIntakeRepository intakeRepository;
    private final InventoryUnitRepository inventoryUnitRepository;

    public UsedDeviceIntakeServiceImpl(
            UsedDeviceIntakeRepository intakeRepository,
            InventoryUnitRepository inventoryUnitRepository) {

        this.intakeRepository = intakeRepository;
        this.inventoryUnitRepository = inventoryUnitRepository;
    }

    // =========================================================
    // RECEIVE USED DEVICE
    // =========================================================

    @Override
    public UsedDeviceIntakeResponse receiveUsedDevice(
            CreateUsedDeviceIntakeRequest request) {

        if (request == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Intake request is required");
        }

        validateProductAndLocation(request);

        String serialNumber = normalize(request.getSerialNumber());
        String imei = normalize(request.getImei());

        if (serialNumber == null && imei == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Serial number or IMEI is required");
        }

        if (request.getSourceType() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Source type is required");
        }

        if (serialNumber != null
                && intakeRepository.existsBySerialNumber(serialNumber)) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "A used device with this serial number already exists in intake");
        }

        if (imei != null
                && intakeRepository.existsByImei(imei)) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "A used device with this IMEI already exists in intake");
        }

        if (serialNumber != null
                && inventoryUnitRepository.existsBySerialNumber(serialNumber)) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "A device with this serial number already exists in inventory");
        }

        if (imei != null
                && inventoryUnitRepository.existsByImei(imei)) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "A device with this IMEI already exists in inventory");
        }

        UsedDeviceIntake intake = new UsedDeviceIntake();

        intake.setProductId(request.getProductId());
        intake.setSku(request.getSku().trim());
        intake.setLocationId(request.getLocationId());

        intake.setSerialNumber(serialNumber);
        intake.setImei(imei);

        intake.setSourceType(request.getSourceType());
        intake.setSourceReference(
                normalize(request.getSourceReference()));

        intake.setDeviceCondition(UsedDeviceCondition.UNKNOWN);

        intake.setIntakeStatus(
                UsedDeviceIntakeStatus.RECEIVED);

        intake.setReceivedAt(Instant.now());

        UsedDeviceIntake saved = intakeRepository.save(intake);

        log.info(
                "Used device intake created successfully. Intake ID: {}",
                saved.getId());

        return mapToResponse(saved);
    }

    // =========================================================
    // START USED DEVICE INSPECTION
    // =========================================================

    @Override
    public UsedDeviceIntakeResponse startInspection(Long intakeId) {

        validatePositiveId(intakeId, "Intake ID");

        UsedDeviceIntake intake = findIntakeForUpdate(intakeId);

        if (intake.getIntakeStatus()
                != UsedDeviceIntakeStatus.RECEIVED) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Only received devices can start inspection");
        }

        intake.setIntakeStatus(
                UsedDeviceIntakeStatus.UNDER_INSPECTION);

        UsedDeviceIntake updated = intakeRepository.save(intake);

        log.info(
                "Inspection started for used device intake ID: {}",
                intakeId);

        return mapToResponse(updated);
    }

    // =========================================================
    // GET INTAKE BY ID
    // =========================================================

    @Override
    @Transactional(readOnly = true)
    public UsedDeviceIntakeResponse getIntakeById(Long intakeId) {

        return mapToResponse(findIntake(intakeId));
    }

    // =========================================================
    // GET ALL INTAKES
    // =========================================================

    @Override
    @Transactional(readOnly = true)
    public List<UsedDeviceIntakeResponse> getAllIntakes() {

        return intakeRepository.findAll()
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    // =========================================================
    // GET INTAKES BY PRODUCT
    // =========================================================

    @Override
    @Transactional(readOnly = true)
    public List<UsedDeviceIntakeResponse> getIntakesByProductId(
            Long productId) {

        validatePositiveId(productId, "Product ID");

        return intakeRepository.findByProductId(productId)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    // =========================================================
    // GET INTAKES BY LOCATION
    // =========================================================

    @Override
    @Transactional(readOnly = true)
    public List<UsedDeviceIntakeResponse> getIntakesByLocationId(
            Long locationId) {

        validatePositiveId(locationId, "Location ID");

        return intakeRepository.findByLocationId(locationId)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    // =========================================================
    // GET INTAKES BY STATUS
    // =========================================================

    @Override
    @Transactional(readOnly = true)
    public List<UsedDeviceIntakeResponse> getIntakesByStatus(
            UsedDeviceIntakeStatus status) {

        if (status == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Intake status is required");
        }

        return intakeRepository.findByIntakeStatus(status)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    // =========================================================
    // GET INTAKES BY SOURCE TYPE
    // =========================================================

    @Override
    @Transactional(readOnly = true)
    public List<UsedDeviceIntakeResponse> getIntakesBySourceType(
            UsedDeviceSourceType sourceType) {

        if (sourceType == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Source type is required");
        }

        return intakeRepository.findBySourceType(sourceType)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    // =========================================================
    // INSPECT USED DEVICE
    // =========================================================

    @Override
    public UsedDeviceIntakeResponse inspectUsedDevice(
            Long intakeId,
            InspectUsedDeviceIntakeRequest request) {

        validatePositiveId(intakeId, "Intake ID");
        validateInspectionRequest(request);

        UsedDeviceIntake intake = findIntakeForUpdate(intakeId);

        if (intake.getIntakeStatus() != UsedDeviceIntakeStatus.RECEIVED
                && intake.getIntakeStatus()
                != UsedDeviceIntakeStatus.UNDER_INSPECTION) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Only received or under-inspection devices can be inspected");
        }

        applyInspection(intake, request);

        UsedDeviceIntake updated = intakeRepository.save(intake);

        log.info(
                "Used device intake {} inspected. Status: {}",
                intakeId,
                updated.getIntakeStatus());

        return mapToResponse(updated);
    }

    // =========================================================
    // REINSPECT FAILED USED DEVICE
    // =========================================================

    @Override
    public UsedDeviceIntakeResponse reinspectFailedDevice(
            Long intakeId,
            InspectUsedDeviceIntakeRequest request) {

        validatePositiveId(intakeId, "Intake ID");
        validateInspectionRequest(request);

        UsedDeviceIntake intake = findIntakeForUpdate(intakeId);

        if (intake.getIntakeStatus()
                != UsedDeviceIntakeStatus.REFURBISHMENT_FAILED) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Only devices with failed refurbishment can be reinspected");
        }

        applyInspection(intake, request);

        UsedDeviceIntake updated = intakeRepository.save(intake);

        log.info(
                "Failed device intake {} reinspected. New status: {}",
                intakeId,
                updated.getIntakeStatus());

        return mapToResponse(updated);
    }

    // =========================================================
    // APPLY INSPECTION RESULT
    // =========================================================

    private void applyInspection(
            UsedDeviceIntake intake,
            InspectUsedDeviceIntakeRequest request) {

        if (Boolean.TRUE.equals(request.getApproved())
                && request.getDeviceCondition()
                == UsedDeviceCondition.NON_FUNCTIONAL) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "A non-functional device cannot be approved for refurbishment");
        }

        intake.setDeviceCondition(request.getDeviceCondition());

        intake.setInspectionNotes(
                request.getInspectionNotes().trim());

        intake.setInspectedAt(Instant.now());

        if (Boolean.TRUE.equals(request.getApproved())) {

            intake.setIntakeStatus(
                    UsedDeviceIntakeStatus.APPROVED_FOR_REFURBISHMENT);

        } else {

            intake.setIntakeStatus(
                    UsedDeviceIntakeStatus.REJECTED);
        }
    }

    // =========================================================
    // VALIDATE INSPECTION REQUEST
    // =========================================================

    private void validateInspectionRequest(
            InspectUsedDeviceIntakeRequest request) {

        if (request == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Inspection request is required");
        }

        if (request.getApproved() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Approval decision is required");
        }

        if (request.getDeviceCondition() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Device condition is required");
        }

        if (request.getInspectionNotes() == null
                || request.getInspectionNotes().isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Inspection notes are required");
        }
    }

    // =========================================================
    // FIND INTAKE WITH DATABASE LOCK
    // =========================================================

    private UsedDeviceIntake findIntakeForUpdate(Long intakeId) {

        return intakeRepository.findByIdForUpdate(intakeId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Used device intake not found: " + intakeId));
    }

    // =========================================================
    // FIND INTAKE
    // =========================================================

    private UsedDeviceIntake findIntake(Long intakeId) {

        validatePositiveId(intakeId, "Intake ID");

        return intakeRepository.findById(intakeId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Used device intake not found: " + intakeId));
    }

    // =========================================================
    // VALIDATE PRODUCT AND LOCATION
    // =========================================================

    private void validateProductAndLocation(
            CreateUsedDeviceIntakeRequest request) {

        validatePositiveId(request.getProductId(), "Product ID");

        validatePositiveId(request.getLocationId(), "Location ID");

        if (request.getSku() == null || request.getSku().isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "SKU is required");
        }
    }

    // =========================================================
    // VALIDATE POSITIVE ID
    // =========================================================

    private void validatePositiveId(Long id, String fieldName) {

        if (id == null || id <= 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    fieldName + " must be greater than zero");
        }
    }

    // =========================================================
    // NORMALIZE STRING
    // =========================================================

    private String normalize(String value) {

        if (value == null || value.isBlank()) {
            return null;
        }

        return value.trim();
    }

    // =========================================================
    // MAP ENTITY TO RESPONSE
    // =========================================================

    private UsedDeviceIntakeResponse mapToResponse(
            UsedDeviceIntake intake) {

        return new UsedDeviceIntakeResponse(
                intake.getId(),
                intake.getProductId(),
                intake.getSku(),
                intake.getLocationId(),
                intake.getSerialNumber(),
                intake.getImei(),
                intake.getSourceType(),
                intake.getSourceReference(),
                intake.getDeviceCondition(),
                intake.getIntakeStatus(),
                intake.getInspectionNotes(),
                intake.getReceivedAt(),
                intake.getInspectedAt(),
                intake.getCreatedAt(),
                intake.getUpdatedAt()
        );
    }
}
