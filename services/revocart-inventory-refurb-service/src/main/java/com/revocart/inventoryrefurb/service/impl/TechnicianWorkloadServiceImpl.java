
package com.revocart.inventoryrefurb.service.impl;

import com.revocart.inventoryrefurb.dto.response.TechnicianWorkloadResponse;
import com.revocart.inventoryrefurb.entity.RefurbishmentAttempt;
import com.revocart.inventoryrefurb.entity.RefurbishmentJob;
import com.revocart.inventoryrefurb.entity.RefurbishmentStatus;
import com.revocart.inventoryrefurb.repository.RefurbishmentAttemptRepository;
import com.revocart.inventoryrefurb.repository.RefurbishmentJobRepository;
import com.revocart.inventoryrefurb.service.TechnicianWorkloadService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
public class TechnicianWorkloadServiceImpl
        implements TechnicianWorkloadService {

    private static final String UNASSIGNED = "UNASSIGNED";

    private final RefurbishmentJobRepository jobRepository;
    private final RefurbishmentAttemptRepository attemptRepository;

    public TechnicianWorkloadServiceImpl(
            RefurbishmentJobRepository jobRepository,
            RefurbishmentAttemptRepository attemptRepository) {

        this.jobRepository = jobRepository;
        this.attemptRepository = attemptRepository;
    }

    @Override
    public List<TechnicianWorkloadResponse> getAllTechnicianWorkloads() {

        List<RefurbishmentJob> jobs =
                jobRepository.findAllByOrderByCreatedAtDesc();

        List<RefurbishmentAttempt> attempts =
                attemptRepository.findAll();

        Map<String, TechnicianWorkloadResponse> workloadMap =
                new LinkedHashMap<>();

        // Group jobs by assigned technician.
        for (RefurbishmentJob job : jobs) {

            String technician = normalizeName(job.getTechnicianName());

            TechnicianWorkloadResponse response =
                    workloadMap.computeIfAbsent(
                            technician,
                            this::createResponse
                    );

            response.setTotalJobs(response.getTotalJobs() + 1);

            if (job.getStatus() == RefurbishmentStatus.PENDING) {
                response.setPendingJobs(
                        response.getPendingJobs() + 1);
            } else if (job.getStatus() == RefurbishmentStatus.IN_PROGRESS) {
                response.setInProgressJobs(
                        response.getInProgressJobs() + 1);
            } else if (job.getStatus() == RefurbishmentStatus.COMPLETED) {
                response.setCompletedJobs(
                        response.getCompletedJobs() + 1);
            } else if (job.getStatus() == RefurbishmentStatus.FAILED) {
                response.setFailedJobs(
                        response.getFailedJobs() + 1);
            } else if (job.getStatus() == RefurbishmentStatus.CANCELLED) {
                response.setCancelledJobs(
                        response.getCancelledJobs() + 1);
            }
        }

        // Group attempts by the technician who handled each attempt.
        for (RefurbishmentAttempt attempt : attempts) {

            String technician =
                    normalizeName(attempt.getTechnicianName());

            TechnicianWorkloadResponse response =
                    workloadMap.computeIfAbsent(
                            technician,
                            this::createResponse
                    );

            response.setTotalAttempts(
                    response.getTotalAttempts() + 1
            );

            if (attempt.getAttemptNumber() != null
                    && attempt.getAttemptNumber() > 1) {

                response.setRetryAttempts(
                        response.getRetryAttempts() + 1
                );
            }
        }

        List<TechnicianWorkloadResponse> result =
                new ArrayList<>(workloadMap.values());

        result.sort(
                Comparator.comparing(
                        TechnicianWorkloadResponse::getTechnicianName,
                        String.CASE_INSENSITIVE_ORDER
                )
        );

        return result;
    }

    @Override
    public TechnicianWorkloadResponse getTechnicianWorkload(
            String technicianName) {

        if (technicianName == null || technicianName.isBlank()) {
            throw new IllegalArgumentException(
                    "Technician name is required"
            );
        }

        String requestedName = normalizeName(technicianName);

        return getAllTechnicianWorkloads()
                .stream()
                .filter(response ->
                        response.getTechnicianName()
                                .equalsIgnoreCase(requestedName))
                .findFirst()
                .orElseGet(() -> createResponse(requestedName));
    }

    private TechnicianWorkloadResponse createResponse(String name) {

        TechnicianWorkloadResponse response =
                new TechnicianWorkloadResponse();

        response.setTechnicianName(name);

        return response;
    }

    private String normalizeName(String name) {

        if (name == null || name.isBlank()) {
            return UNASSIGNED;
        }

        return name.trim();
    }
}
