package com.revocart.inventoryrefurb.service.impl;

import com.revocart.inventoryrefurb.dto.request.CompleteRefurbishmentRequest;
import com.revocart.inventoryrefurb.dto.request.CreateRefurbishmentRequest;
import com.revocart.inventoryrefurb.dto.request.CreateUsedDeviceRefurbishmentRequest;
import com.revocart.inventoryrefurb.dto.response.RefurbishmentResponse;

import com.revocart.inventoryrefurb.entity.*;

import com.revocart.inventoryrefurb.repository.InventoryBalanceRepository;
import com.revocart.inventoryrefurb.repository.InventoryMovementRepository;
import com.revocart.inventoryrefurb.repository.InventoryUnitRepository;
import com.revocart.inventoryrefurb.repository.RefurbishmentJobRepository;
import com.revocart.inventoryrefurb.repository.RefurbishmentAttemptRepository;
import com.revocart.inventoryrefurb.repository.UsedDeviceIntakeRepository;

import com.revocart.inventoryrefurb.service.RefurbishmentService;

import jakarta.persistence.EntityNotFoundException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
@Transactional
public class RefurbishmentServiceImpl implements RefurbishmentService {

    private static final Logger log =
            LoggerFactory.getLogger(RefurbishmentServiceImpl.class);

    private final InventoryBalanceRepository balanceRepository;
    private final InventoryMovementRepository movementRepository;
    private final RefurbishmentJobRepository jobRepository;
    private final InventoryUnitRepository unitRepository;
    private final UsedDeviceIntakeRepository usedDeviceIntakeRepository;
    private final RefurbishmentAttemptRepository attemptRepository;

    public RefurbishmentServiceImpl(
            RefurbishmentJobRepository jobRepository,
            InventoryUnitRepository unitRepository,
            InventoryBalanceRepository balanceRepository,
            InventoryMovementRepository movementRepository,
            UsedDeviceIntakeRepository usedDeviceIntakeRepository,
            RefurbishmentAttemptRepository attemptRepository) {

        this.jobRepository = jobRepository;
        this.unitRepository = unitRepository;
        this.balanceRepository = balanceRepository;
        this.movementRepository = movementRepository;
        this.usedDeviceIntakeRepository = usedDeviceIntakeRepository;
        this.attemptRepository = attemptRepository;
    }

    // =========================================================
    // CREATE REFURBISHMENT JOB FOR EXISTING INVENTORY UNIT
    // =========================================================

    @Override
    public RefurbishmentResponse createRefurbishmentJob(
            CreateRefurbishmentRequest request) {

        if (request == null || request.getInventoryUnitId() == null) {
            throw new IllegalArgumentException(
                    "Inventory unit ID is required");
        }

        InventoryUnit unit = unitRepository
                .findByIdForUpdate(request.getInventoryUnitId())
                .orElseThrow(() -> new EntityNotFoundException(
                        "Inventory unit not found: "
                                + request.getInventoryUnitId()));

        if (unit.getStatus() != StockUnitStatus.AVAILABLE) {
            throw new IllegalArgumentException(
                    "Only available inventory units can enter refurbishment");
        }

        boolean activeJobExists =
                jobRepository.existsByInventoryUnit_IdAndStatusIn(
                        unit.getId(),
                        List.of(
                                RefurbishmentStatus.PENDING,
                                RefurbishmentStatus.IN_PROGRESS
                        )
                );

        if (activeJobExists) {
            throw new IllegalArgumentException(
                    "An active refurbishment job already exists "
                            + "for this inventory unit");
        }

        RefurbishmentJob job = new RefurbishmentJob();

        job.setInventoryUnit(unit);
        job.setUsedDeviceIntake(null);
        job.setReason(request.getReason());
        job.setTechnicianName(request.getTechnicianName());
        job.setStatus(RefurbishmentStatus.PENDING);

        RefurbishmentJob savedJob = jobRepository.save(job);
        createAttempt(savedJob, 1);

        log.info(
                "Refurbishment job created for inventory unit {}. Job ID: {}",
                unit.getId(),
                savedJob.getId());

        return mapToResponse(savedJob);
    }

    // =========================================================
    // CREATE REFURBISHMENT JOB FROM USED DEVICE INTAKE
    // =========================================================

    @Override
    public RefurbishmentResponse createUsedDeviceRefurbishmentJob(
            CreateUsedDeviceRefurbishmentRequest request) {

        if (request == null) {
            throw new IllegalArgumentException(
                    "Used device refurbishment request is required");
        }

        if (request.getUsedDeviceIntakeId() == null
                || request.getUsedDeviceIntakeId() <= 0) {

            throw new IllegalArgumentException(
                    "Valid used device intake ID is required");
        }

        if (request.getReason() == null
                || request.getReason().isBlank()) {

            throw new IllegalArgumentException(
                    "Refurbishment reason is required");
        }

        UsedDeviceIntake intake = usedDeviceIntakeRepository
                .findByIdForUpdate(request.getUsedDeviceIntakeId())
                .orElseThrow(() -> new EntityNotFoundException(
                        "Used device intake not found: "
                                + request.getUsedDeviceIntakeId()));

        if (intake.getIntakeStatus()
                != UsedDeviceIntakeStatus.APPROVED_FOR_REFURBISHMENT) {

            throw new IllegalArgumentException(
                    "Only approved used devices can enter refurbishment");
        }

        if (jobRepository.existsByUsedDeviceIntake_Id(intake.getId())) {
            throw new IllegalArgumentException(
                    "A refurbishment job already exists for this intake");
        }

        RefurbishmentJob job = new RefurbishmentJob();

        job.setInventoryUnit(null);
        job.setUsedDeviceIntake(intake);
        job.setReason(request.getReason().trim());

        job.setTechnicianName(
                request.getTechnicianName() == null
                        || request.getTechnicianName().isBlank()
                        ? null
                        : request.getTechnicianName().trim());

        job.setStatus(RefurbishmentStatus.PENDING);

        RefurbishmentJob savedJob = jobRepository.save(job);
        createAttempt(savedJob, 1);

        log.info(
                "Used device refurbishment job created. Intake ID: {}, Job ID: {}",
                intake.getId(),
                savedJob.getId());

        return mapToResponse(savedJob);
    }

    // =========================================================
    // START REFURBISHMENT
    // =========================================================

    @Override
    public RefurbishmentResponse startRefurbishment(Long jobId) {

        RefurbishmentJob job = findJobForUpdate(jobId);

        if (job.getStatus() != RefurbishmentStatus.PENDING) {
            throw new IllegalArgumentException(
                    "Only pending refurbishment jobs can be started");
        }

        // USED DEVICE INTAKE WORKFLOW

        if (job.getUsedDeviceIntake() != null) {

            UsedDeviceIntake intake = usedDeviceIntakeRepository
                    .findByIdForUpdate(job.getUsedDeviceIntake().getId())
                    .orElseThrow(() -> new EntityNotFoundException(
                            "Used device intake not found"));

            if (intake.getIntakeStatus()
                    != UsedDeviceIntakeStatus.APPROVED_FOR_REFURBISHMENT) {

                throw new IllegalArgumentException(
                        "Used device intake is not approved for refurbishment");
            }

            // No inventory deduction because the device
            // has not yet entered sellable inventory.

            job.setStatus(RefurbishmentStatus.IN_PROGRESS);
            job.setStartedAt(Instant.now());
            updateLatestAttempt(job, RefurbishmentStatus.IN_PROGRESS);

            log.info(
                    "Used device refurbishment started. Job ID: {}",
                    job.getId());

            return mapToResponse(job);
        }

        // EXISTING INVENTORY UNIT WORKFLOW

        if (job.getInventoryUnit() == null) {
            throw new IllegalArgumentException(
                    "Refurbishment job has no associated source device");
        }

        InventoryUnit unit = unitRepository
                .findByIdForUpdate(job.getInventoryUnit().getId())
                .orElseThrow(() -> new EntityNotFoundException(
                        "Inventory unit not found"));

        if (unit.getStatus() != StockUnitStatus.AVAILABLE) {
            throw new IllegalArgumentException(
                    "Only available inventory units can be refurbished");
        }

        if (unit.getInventoryBalance() == null) {
            throw new IllegalArgumentException(
                    "Inventory unit is not associated with an inventory balance");
        }

        InventoryBalance sourceBalance = balanceRepository
                .findByIdForUpdate(unit.getInventoryBalance().getId())
                .orElseThrow(() -> new EntityNotFoundException(
                        "Source inventory balance not found"));

        if (sourceBalance.getAvailableQuantity() < 1) {
            throw new IllegalArgumentException(
                    "Insufficient available stock to start refurbishment");
        }

        int quantityBefore = sourceBalance.getQuantityOnHand();

        sourceBalance.setQuantityOnHand(quantityBefore - 1);

        unit.setStatus(StockUnitStatus.UNDER_REFURBISHMENT);

        job.setStatus(RefurbishmentStatus.IN_PROGRESS);
        job.setStartedAt(Instant.now());
        updateLatestAttempt(job, RefurbishmentStatus.IN_PROGRESS);

        balanceRepository.save(sourceBalance);

        recordMovement(
                sourceBalance,
                -1,
                quantityBefore,
                sourceBalance.getQuantityOnHand(),
                "Inventory unit moved into refurbishment",
                "REFURB-" + job.getId());

        return mapToResponse(job);
    }

    // =========================================================
    // COMPLETE REFURBISHMENT
    // =========================================================

    @Override
    public RefurbishmentResponse completeRefurbishment(
            Long jobId,
            CompleteRefurbishmentRequest request) {

        if (request == null) {
            throw new IllegalArgumentException(
                    "Refurbishment completion request is required");
        }

        RefurbishmentJob job = findJobForUpdate(jobId);

        if (job.getStatus() != RefurbishmentStatus.IN_PROGRESS) {
            throw new IllegalArgumentException(
                    "Only in-progress refurbishment jobs can be completed");
        }

        if (request.getGrade() == null) {
            throw new IllegalArgumentException(
                    "Refurbishment grade is required");
        }

        RefurbishmentGrade grade = request.getGrade();

        // QUALITY CONTROL VALIDATION

        boolean functionalPassed = request.getFunctionalTestPassed();
        boolean safetyPassed = request.getSafetyInspectionPassed();

        if (grade != RefurbishmentGrade.GRADE_D
                && (!functionalPassed || !safetyPassed)) {

            throw new IllegalArgumentException(
                    "Grades A, B and C require functional and safety tests to pass");
        }

        String qcChecklist =
                "Functional Test: "
                        + (functionalPassed ? "PASSED" : "FAILED")
                        + "; Safety Inspection: "
                        + (safetyPassed ? "PASSED" : "FAILED")
                        + "; Cosmetic Inspection: "
                        + (request.getCosmeticInspectionPassed()
                        ? "PASSED" : "FAILED")
                        + "; Accessories Verified: "
                        + (request.getAccessoriesVerified()
                        ? "YES" : "NO")
                        + "; Technician Notes: "
                        + request.getInspectionNotes();

        job.setInspectionNotes(qcChecklist);
        job.setGrade(grade);
        job.setRepairNotes(request.getRepairNotes());
        job.setCompletedAt(Instant.now());

        // GRADE D: REFURBISHMENT FAILED

        if (grade == RefurbishmentGrade.GRADE_D) {

            job.setStatus(RefurbishmentStatus.FAILED);
            updateLatestAttempt(job, RefurbishmentStatus.FAILED);

            if (job.getInventoryUnit() != null) {

                InventoryUnit unit = unitRepository
                        .findByIdForUpdate(job.getInventoryUnit().getId())
                        .orElseThrow(() -> new EntityNotFoundException(
                                "Inventory unit not found"));

                unit.setStatus(StockUnitStatus.DAMAGED);
            }

            // Update used-device intake status.

            if (job.getUsedDeviceIntake() != null) {

                UsedDeviceIntake intake = usedDeviceIntakeRepository
                        .findByIdForUpdate(
                                job.getUsedDeviceIntake().getId())
                        .orElseThrow(() -> new EntityNotFoundException(
                                "Used device intake not found"));

                intake.setIntakeStatus(
                        UsedDeviceIntakeStatus.REFURBISHMENT_FAILED);
            }

            log.warn(
                    "Refurbishment failed with grade D. Job ID: {}",
                    job.getId());

            return mapToResponse(job);
        }

        // EXISTING INVENTORY UNIT REFURBISHMENT SUCCESS

        if (job.getInventoryUnit() != null) {

            InventoryUnit unit = unitRepository
                    .findByIdForUpdate(job.getInventoryUnit().getId())
                    .orElseThrow(() -> new EntityNotFoundException(
                            "Inventory unit not found"));

            InventoryBalance sourceBalance = unit.getInventoryBalance();

            if (sourceBalance == null) {
                throw new IllegalArgumentException(
                        "Inventory unit is not associated with an inventory balance");
            }

            InventoryBalance destinationBalance =
                    getOrCreateRefurbishedBalance(sourceBalance);

            int quantityBefore = destinationBalance.getQuantityOnHand();

            destinationBalance.setQuantityOnHand(quantityBefore + 1);

            unit.setInventoryBalance(destinationBalance);
            unit.setStatus(StockUnitStatus.AVAILABLE);

            job.setStatus(RefurbishmentStatus.COMPLETED);
            updateLatestAttempt(job, RefurbishmentStatus.COMPLETED);

            balanceRepository.save(destinationBalance);

            recordMovement(
                    destinationBalance,
                    1,
                    quantityBefore,
                    destinationBalance.getQuantityOnHand(),
                    "Refurbishment completed with grade " + grade,
                    "REFURB-" + job.getId());

            log.info(
                    "Existing inventory refurbishment completed. Job ID: {}",
                    job.getId());

            return mapToResponse(job);
        }

        // USED DEVICE INTAKE REFURBISHMENT SUCCESS

        if (job.getUsedDeviceIntake() == null) {
            throw new IllegalArgumentException(
                    "Refurbishment job has no associated source device");
        }

        UsedDeviceIntake intake = usedDeviceIntakeRepository
                .findByIdForUpdate(job.getUsedDeviceIntake().getId())
                .orElseThrow(() -> new EntityNotFoundException(
                        "Used device intake not found"));

        if (intake.getIntakeStatus()
                != UsedDeviceIntakeStatus.APPROVED_FOR_REFURBISHMENT) {

            throw new IllegalArgumentException(
                    "Used device intake is not in an approved state");
        }

        // Validate serial number against existing inventory units.

        if (intake.getSerialNumber() != null
                && unitRepository.existsBySerialNumber(intake.getSerialNumber())) {

            throw new IllegalArgumentException(
                    "An inventory unit with this serial number already exists: "
                            + intake.getSerialNumber());
        }

        // Validate IMEI against existing inventory units.

        if (intake.getImei() != null
                && unitRepository.existsByImei(intake.getImei())) {

            throw new IllegalArgumentException(
                    "An inventory unit with this IMEI already exists: "
                            + intake.getImei());
        }

        InventoryBalance destinationBalance =
                getOrCreateRefurbishedBalance(
                        intake.getProductId(),
                        intake.getSku(),
                        intake.getLocationId());

        int quantityBefore = destinationBalance.getQuantityOnHand();

        destinationBalance.setQuantityOnHand(quantityBefore + 1);

        balanceRepository.save(destinationBalance);

        // Create inventory unit only after successful validation.

        InventoryUnit newUnit = new InventoryUnit();

        newUnit.setInventoryBalance(destinationBalance);
        newUnit.setSerialNumber(intake.getSerialNumber());
        newUnit.setImei(intake.getImei());
        newUnit.setStatus(StockUnitStatus.AVAILABLE);

        InventoryUnit savedUnit = unitRepository.save(newUnit);

        // Mark intake as converted to inventory.

        intake.setIntakeStatus(
                UsedDeviceIntakeStatus.CONVERTED_TO_INVENTORY);

        recordMovement(
                destinationBalance,
                1,
                quantityBefore,
                destinationBalance.getQuantityOnHand(),
                "Used device refurbished successfully with grade " + grade,
                "REFURB-" + job.getId());

        // Preserve both source intake and generated inventory unit.

        job.setInventoryUnit(savedUnit);
        job.setStatus(RefurbishmentStatus.COMPLETED);
        updateLatestAttempt(job, RefurbishmentStatus.COMPLETED);

        log.info(
                "Used device converted into refurbished inventory. "
                        + "Intake ID: {}, Inventory Unit ID: {}, Job ID: {}",
                intake.getId(),
                savedUnit.getId(),
                job.getId());

        return mapToResponse(job);
    }


    @Override
    public RefurbishmentResponse retryFailedRefurbishment(Long jobId) {

        RefurbishmentJob job = findJobForUpdate(jobId);
        // Prevent retry when another attempt is already active.
        boolean activeAttemptExists =
                attemptRepository.existsByRefurbishmentJob_IdAndStatusIn(
                        job.getId(),
                        List.of(
                                RefurbishmentStatus.PENDING,
                                RefurbishmentStatus.IN_PROGRESS
                        )
                );

        if (activeAttemptExists) {
            throw new IllegalArgumentException(
                    "An active refurbishment attempt already exists for this job"
            );
        }

        if (job.getStatus() != RefurbishmentStatus.FAILED) {
            throw new IllegalArgumentException(
                    "Only failed refurbishment jobs can be retried"
            );
        }

        // Retrieve the previous attempt.
        RefurbishmentAttempt previousAttempt = attemptRepository
                .findFirstByRefurbishmentJob_IdOrderByAttemptNumberDesc(
                        job.getId()
                )
                .orElse(null);

        // Support jobs that existed before attempt tracking.
        if (previousAttempt == null) {

            previousAttempt = createAttempt(job, 1);

            previousAttempt.setStatus(RefurbishmentStatus.FAILED);
            previousAttempt.setGrade(job.getGrade());
            previousAttempt.setRepairNotes(job.getRepairNotes());
            previousAttempt.setInspectionNotes(job.getInspectionNotes());
            previousAttempt.setCompletedAt(job.getCompletedAt());

            attemptRepository.save(previousAttempt);
        }

        if (previousAttempt.getStatus() != RefurbishmentStatus.FAILED) {
            throw new IllegalArgumentException(
                    "The latest refurbishment attempt is not failed"
            );
        }

        int nextAttemptNumber = previousAttempt.getAttemptNumber() + 1;

        // USED DEVICE WORKFLOW
        if (job.getUsedDeviceIntake() != null) {

            UsedDeviceIntake intake = usedDeviceIntakeRepository
                    .findByIdForUpdate(job.getUsedDeviceIntake().getId())
                    .orElseThrow(() -> new EntityNotFoundException(
                            "Used device intake not found"
                    ));

            if (intake.getIntakeStatus()
                    != UsedDeviceIntakeStatus.APPROVED_FOR_REFURBISHMENT) {

                throw new IllegalArgumentException(
                        "Used device must be reinspected and approved before retry"
                );
            }
        }

        // EXISTING INVENTORY UNIT WORKFLOW
        else if (job.getInventoryUnit() != null) {

            InventoryUnit unit = unitRepository
                    .findByIdForUpdate(job.getInventoryUnit().getId())
                    .orElseThrow(() -> new EntityNotFoundException(
                            "Inventory unit not found"
                    ));

            if (unit.getStatus() != StockUnitStatus.DAMAGED) {
                throw new IllegalArgumentException(
                        "Only damaged inventory units can be retried"
                );
            }

            if (unit.getInventoryBalance() == null) {
                throw new IllegalArgumentException(
                        "Inventory unit has no associated inventory balance"
                );
            }

            // Keep the failed unit out of sellable inventory.
            // Its stock quantity was already deducted during the first attempt.
            unit.setStatus(StockUnitStatus.QUARANTINED);
        }

        else {
            throw new IllegalArgumentException(
                    "Refurbishment job has no associated source device"
            );
        }

        // Reopen the same refurbishment job.
        job.setStatus(RefurbishmentStatus.PENDING);
        job.setGrade(null);
        job.setRepairNotes(null);
        job.setInspectionNotes(null);
        job.setStartedAt(null);
        job.setCompletedAt(null);

        // Create a new attempt without modifying the previous attempt.
        createAttempt(job, nextAttemptNumber);

        log.info(
                "Refurbishment retry created. Job ID: {}, Attempt Number: {}",
                job.getId(),
                nextAttemptNumber
        );

        return mapToResponse(job);
    }


    @Override
    public RefurbishmentResponse cancelRefurbishment(
            Long jobId,
            String cancellationReason) {

        if (cancellationReason == null || cancellationReason.isBlank()) {
            throw new IllegalArgumentException(
                    "Cancellation reason is required"
            );
        }

        RefurbishmentJob job = findJobForUpdate(jobId);

        if (job.getStatus() != RefurbishmentStatus.PENDING
                && job.getStatus() != RefurbishmentStatus.IN_PROGRESS) {

            throw new IllegalArgumentException(
                    "Only pending or in-progress refurbishment jobs can be cancelled"
            );
        }

        // Handle existing inventory-unit refurbishment.
        if (job.getInventoryUnit() != null) {

            InventoryUnit unit = unitRepository
                    .findByIdForUpdate(job.getInventoryUnit().getId())
                    .orElseThrow(() -> new EntityNotFoundException(
                            "Inventory unit not found"
                    ));

            if (job.getStatus() == RefurbishmentStatus.IN_PROGRESS) {

                InventoryBalance balance = balanceRepository
                        .findByIdForUpdate(unit.getInventoryBalance().getId())
                        .orElseThrow(() -> new EntityNotFoundException(
                                "Inventory balance not found"
                        ));

                int quantityBefore = balance.getQuantityOnHand();

                balance.setQuantityOnHand(quantityBefore + 1);

                unit.setStatus(StockUnitStatus.AVAILABLE);

                balanceRepository.save(balance);

                recordMovement(
                        balance,
                        1,
                        quantityBefore,
                        balance.getQuantityOnHand(),
                        "Stock restored after refurbishment cancellation",
                        "REFURB-CANCEL-" + job.getId()
                );

            } else {
                // Pending jobs have not deducted inventory.
                unit.setStatus(StockUnitStatus.AVAILABLE);
            }
        }

        // Handle used-device intake refurbishment.
        if (job.getUsedDeviceIntake() != null) {

            UsedDeviceIntake intake = usedDeviceIntakeRepository
                    .findByIdForUpdate(job.getUsedDeviceIntake().getId())
                    .orElseThrow(() -> new EntityNotFoundException(
                            "Used device intake not found"
                    ));

            intake.setIntakeStatus(
                    UsedDeviceIntakeStatus.REFURBISHMENT_CANCELLED
            );
        }

        job.setStatus(RefurbishmentStatus.CANCELLED);
        job.setInspectionNotes(
                "Cancellation reason: " + cancellationReason.trim()
        );
        job.setCompletedAt(Instant.now());

        updateLatestAttempt(
                job,
                RefurbishmentStatus.CANCELLED
        );

        log.info(
                "Refurbishment job cancelled. Job ID: {}, Reason: {}",
                job.getId(),
                cancellationReason
        );

        return mapToResponse(job);
    }

    // =========================================================
    // FAIL REFURBISHMENT
    // =========================================================

    @Override
    public RefurbishmentResponse failRefurbishment(
            Long jobId,
            String failureReason) {

        if (failureReason == null || failureReason.isBlank()) {
            throw new IllegalArgumentException(
                    "Failure reason is required");
        }

        RefurbishmentJob job = findJobForUpdate(jobId);

        if (job.getStatus() != RefurbishmentStatus.IN_PROGRESS) {
            throw new IllegalArgumentException(
                    "Only in-progress jobs can be marked as failed");
        }

        if (job.getInventoryUnit() != null) {

            InventoryUnit unit = unitRepository
                    .findByIdForUpdate(job.getInventoryUnit().getId())
                    .orElseThrow(() -> new EntityNotFoundException(
                            "Inventory unit not found"));

            unit.setStatus(StockUnitStatus.DAMAGED);
        }

        // Update used-device intake status if applicable.

        if (job.getUsedDeviceIntake() != null) {

            UsedDeviceIntake intake = usedDeviceIntakeRepository
                    .findByIdForUpdate(
                            job.getUsedDeviceIntake().getId())
                    .orElseThrow(() -> new EntityNotFoundException(
                            "Used device intake not found"));

            intake.setIntakeStatus(
                    UsedDeviceIntakeStatus.REFURBISHMENT_FAILED);
        }

        job.setStatus(RefurbishmentStatus.FAILED);
        job.setInspectionNotes(failureReason.trim());
        job.setCompletedAt(Instant.now());
        updateLatestAttempt(job, RefurbishmentStatus.FAILED);

        log.warn(
                "Refurbishment job {} failed: {}",
                jobId,
                failureReason);

        return mapToResponse(job);
    }

    // =========================================================
    // GET REFURBISHMENT BY ID
    // =========================================================

    @Override
    @Transactional(readOnly = true)
    public RefurbishmentResponse getRefurbishmentById(Long jobId) {

        RefurbishmentJob job = jobRepository.findById(jobId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Refurbishment job not found: " + jobId));

        return mapToResponse(job);
    }

    // =========================================================
    // GET REFURBISHMENTS BY STATUS
    // =========================================================

    @Override
    @Transactional(readOnly = true)
    public List<RefurbishmentResponse> getRefurbishmentsByStatus(
            RefurbishmentStatus status) {

        return jobRepository.findByStatusOrderByCreatedAtDesc(status)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    // =========================================================
    // GET REFURBISHMENTS BY INVENTORY UNIT
    // =========================================================

    @Override
    @Transactional(readOnly = true)
    public List<RefurbishmentResponse> getRefurbishmentsByInventoryUnit(
            Long inventoryUnitId) {

        return jobRepository
                .findByInventoryUnit_IdOrderByCreatedAtDesc(inventoryUnitId)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    // =========================================================
    // GET REFURBISHMENTS BY USED DEVICE INTAKE
    // =========================================================

    @Override
    @Transactional(readOnly = true)
    public List<RefurbishmentResponse> getRefurbishmentsByUsedDeviceIntake(
            Long intakeId) {

        return jobRepository
                .findByUsedDeviceIntake_IdOrderByCreatedAtDesc(intakeId)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    // =========================================================
    // FIND REFURBISHMENT JOB WITH DATABASE LOCK
    // =========================================================

    private RefurbishmentJob findJobForUpdate(Long jobId) {

        if (jobId == null || jobId <= 0) {
            throw new IllegalArgumentException(
                    "Valid refurbishment job ID is required");
        }

        return jobRepository.findByIdForUpdate(jobId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Refurbishment job not found: " + jobId));
    }

    // =========================================================
    // MAP ENTITY TO RESPONSE DTO
    // =========================================================

    private RefurbishmentResponse mapToResponse(
            RefurbishmentJob job) {

        RefurbishmentResponse response = new RefurbishmentResponse();

        response.setId(job.getId());

        InventoryUnit unit = job.getInventoryUnit();
        UsedDeviceIntake intake = job.getUsedDeviceIntake();

        // Preserve original intake ID even after conversion.

        if (intake != null) {
            response.setUsedDeviceIntakeId(intake.getId());
        }

        if (unit != null) {

            response.setInventoryUnitId(unit.getId());
            response.setSerialNumber(unit.getSerialNumber());
            response.setImei(unit.getImei());

            if (unit.getInventoryBalance() != null) {

                InventoryBalance balance = unit.getInventoryBalance();

                response.setSku(balance.getSku());
                response.setProductId(balance.getProductId());
                response.setLocationId(balance.getLocationId());
            }

        } else if (intake != null) {

            response.setSerialNumber(intake.getSerialNumber());
            response.setImei(intake.getImei());
            response.setSku(intake.getSku());
            response.setProductId(intake.getProductId());
            response.setLocationId(intake.getLocationId());
        }

        response.setReason(job.getReason());
        response.setTechnicianName(job.getTechnicianName());
        response.setStatus(job.getStatus());
        response.setGrade(job.getGrade());
        response.setRepairNotes(job.getRepairNotes());
        response.setInspectionNotes(job.getInspectionNotes());
        response.setStartedAt(job.getStartedAt());
        response.setCompletedAt(job.getCompletedAt());
        response.setCreatedAt(job.getCreatedAt());
        response.setUpdatedAt(job.getUpdatedAt());

        return response;
    }

    // =========================================================
    // GET OR CREATE REFURBISHED BALANCE
    // =========================================================

    private InventoryBalance getOrCreateRefurbishedBalance(
            InventoryBalance sourceBalance) {

        return getOrCreateRefurbishedBalance(
                sourceBalance.getProductId(),
                sourceBalance.getSku(),
                sourceBalance.getLocationId());
    }

    private InventoryBalance getOrCreateRefurbishedBalance(
            Long productId,
            String sku,
            Long locationId) {

        return balanceRepository
                .findByProductLocationAndConditionForUpdate(
                        productId,
                        locationId,
                        ProductCondition.REFURBISHED)
                .orElseGet(() -> {

                    InventoryBalance balance = new InventoryBalance();

                    balance.setProductId(productId);
                    balance.setSku(sku);
                    balance.setLocationId(locationId);

                    balance.setProductCondition(
                            ProductCondition.REFURBISHED);

                    balance.setQuantityOnHand(0);
                    balance.setQuantityReserved(0);

                    return balanceRepository.save(balance);
                });
    }

    // =========================================================
    // REFURBISHMENT ATTEMPT HISTORY
    // =========================================================

    private RefurbishmentAttempt createAttempt(
            RefurbishmentJob job,
            Integer attemptNumber) {

        RefurbishmentAttempt attempt = new RefurbishmentAttempt();

        attempt.setRefurbishmentJob(job);
        attempt.setAttemptNumber(attemptNumber);
        attempt.setStatus(RefurbishmentStatus.PENDING);
        attempt.setTechnicianName(job.getTechnicianName());
        attempt.setReason(job.getReason());

        return attemptRepository.save(attempt);
    }

    private void updateLatestAttempt(
            RefurbishmentJob job,
            RefurbishmentStatus status) {

        RefurbishmentAttempt attempt = attemptRepository
                .findFirstByRefurbishmentJob_IdOrderByAttemptNumberDesc(
                        job.getId()
                )
                .orElseGet(() -> {
                    Integer nextAttemptNumber =
                            attemptRepository.findNextAttemptNumber(job.getId());

                    return createAttempt(
                            job,
                            nextAttemptNumber == null ? 1 : nextAttemptNumber
                    );
                });

        attempt.setStatus(status);
        attempt.setTechnicianName(job.getTechnicianName());
        attempt.setReason(job.getReason());
        attempt.setGrade(job.getGrade());
        attempt.setRepairNotes(job.getRepairNotes());
        attempt.setInspectionNotes(job.getInspectionNotes());

        if (status == RefurbishmentStatus.IN_PROGRESS) {
            attempt.setStartedAt(job.getStartedAt());
        }

        if (status == RefurbishmentStatus.COMPLETED
                || status == RefurbishmentStatus.FAILED
                || status == RefurbishmentStatus.CANCELLED) {

            attempt.setCompletedAt(job.getCompletedAt());
        }

        attemptRepository.save(attempt);
    }

    // =========================================================
    // RECORD INVENTORY MOVEMENT
    // =========================================================

    private void recordMovement(
            InventoryBalance balance,
            int quantityChange,
            int quantityBefore,
            int quantityAfter,
            String reason,
            String referenceId) {

        InventoryMovement movement = new InventoryMovement();

        movement.setInventoryBalance(balance);

        movement.setMovementType(
                StockMovementType.STOCK_TRANSFERRED);

        movement.setQuantityChange(quantityChange);
        movement.setQuantityBefore(quantityBefore);
        movement.setQuantityAfter(quantityAfter);
        movement.setReason(reason);
        movement.setReferenceId(referenceId);

        movementRepository.save(movement);
    }
}
