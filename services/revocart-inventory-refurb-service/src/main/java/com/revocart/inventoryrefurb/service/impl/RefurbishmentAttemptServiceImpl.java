
package com.revocart.inventoryrefurb.service.impl;

import com.revocart.inventoryrefurb.dto.response.RefurbishmentAttemptResponse;
import com.revocart.inventoryrefurb.entity.RefurbishmentAttempt;
import com.revocart.inventoryrefurb.entity.RefurbishmentStatus;
import com.revocart.inventoryrefurb.mapper.RefurbishmentAttemptMapper;
import com.revocart.inventoryrefurb.repository.RefurbishmentAttemptRepository;
import com.revocart.inventoryrefurb.repository.RefurbishmentJobRepository;
import com.revocart.inventoryrefurb.service.RefurbishmentAttemptService;

import jakarta.persistence.EntityNotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class RefurbishmentAttemptServiceImpl
        implements RefurbishmentAttemptService {

    private final RefurbishmentAttemptRepository attemptRepository;
    private final RefurbishmentJobRepository jobRepository;

    public RefurbishmentAttemptServiceImpl(
            RefurbishmentAttemptRepository attemptRepository,
            RefurbishmentJobRepository jobRepository) {

        this.attemptRepository = attemptRepository;
        this.jobRepository = jobRepository;
    }

    @Override
    public List<RefurbishmentAttemptResponse> getAttemptsByJobId(
            Long jobId) {

        validateJobExists(jobId);

        return attemptRepository
                .findByRefurbishmentJob_IdOrderByAttemptNumberAsc(jobId)
                .stream()
                .map(RefurbishmentAttemptMapper::toResponse)
                .toList();
    }

    @Override
    public RefurbishmentAttemptResponse getAttemptById(
            Long attemptId) {

        RefurbishmentAttempt attempt = attemptRepository.findById(attemptId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Refurbishment attempt not found with ID: " + attemptId
                ));

        return RefurbishmentAttemptMapper.toResponse(attempt);
    }

    @Override
    public List<RefurbishmentAttemptResponse> getAttemptsByStatus(
            RefurbishmentStatus status) {

        if (status == null) {
            throw new IllegalArgumentException(
                    "Refurbishment attempt status is required"
            );
        }

        return attemptRepository
                .findByStatusOrderByCreatedAtDesc(status)
                .stream()
                .map(RefurbishmentAttemptMapper::toResponse)
                .toList();
    }

    @Override
    public List<RefurbishmentAttemptResponse> getAttemptsByJobIdAndStatus(
            Long jobId,
            RefurbishmentStatus status) {

        validateJobExists(jobId);

        if (status == null) {
            throw new IllegalArgumentException(
                    "Refurbishment attempt status is required"
            );
        }

        return attemptRepository
                .findByRefurbishmentJob_IdAndStatus(jobId, status)
                .stream()
                .map(RefurbishmentAttemptMapper::toResponse)
                .toList();
    }


    @Override
    public RefurbishmentAttemptResponse getLatestAttemptByJobId(
            Long jobId) {

        validateJobExists(jobId);

        RefurbishmentAttempt attempt = attemptRepository
                .findFirstByRefurbishmentJob_IdOrderByAttemptNumberDesc(jobId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "No refurbishment attempts found for job ID: " + jobId
                ));

        return RefurbishmentAttemptMapper.toResponse(attempt);
    }

    private void validateJobExists(Long jobId) {

        if (jobId == null || !jobRepository.existsById(jobId)) {
            throw new EntityNotFoundException(
                    "Refurbishment job not found with ID: " + jobId
            );
        }
    }
}
