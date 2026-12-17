
package com.revocart.inventoryrefurb.service.impl;

import com.revocart.inventoryrefurb.dto.response.RefurbishmentReportResponse;
import com.revocart.inventoryrefurb.entity.RefurbishmentAttempt;
import com.revocart.inventoryrefurb.entity.RefurbishmentGrade;
import com.revocart.inventoryrefurb.entity.RefurbishmentJob;
import com.revocart.inventoryrefurb.entity.RefurbishmentStatus;
import com.revocart.inventoryrefurb.repository.RefurbishmentAttemptRepository;
import com.revocart.inventoryrefurb.repository.RefurbishmentJobRepository;
import com.revocart.inventoryrefurb.service.RefurbishmentReportService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class RefurbishmentReportServiceImpl implements RefurbishmentReportService {

    private final RefurbishmentJobRepository jobRepository;
    private final RefurbishmentAttemptRepository attemptRepository;

    public RefurbishmentReportServiceImpl(
            RefurbishmentJobRepository jobRepository,
            RefurbishmentAttemptRepository attemptRepository) {
        this.jobRepository = jobRepository;
        this.attemptRepository = attemptRepository;
    }

    @Override
    public RefurbishmentReportResponse getOverallReport() {

        List<RefurbishmentJob> jobs =
                jobRepository.findAllByOrderByCreatedAtDesc();

        List<RefurbishmentAttempt> attempts =
                attemptRepository.findAll();

        return generateReport(jobs, attempts);
    }

    @Override
    public RefurbishmentReportResponse getReportByDateRange(
            Instant startDate,
            Instant endDate) {

        if (startDate == null || endDate == null) {
            throw new IllegalArgumentException(
                    "Start date and end date are required"
            );
        }

        if (startDate.isAfter(endDate)) {
            throw new IllegalArgumentException(
                    "Start date must be before or equal to end date"
            );
        }

        List<RefurbishmentJob> jobs =
                jobRepository.findAllByOrderByCreatedAtDesc()
                        .stream()
                        .filter(job ->
                                job.getCreatedAt() != null
                                        && !job.getCreatedAt().isBefore(startDate)
                                        && !job.getCreatedAt().isAfter(endDate))
                        .toList();

        Set<Long> jobIds = jobs.stream()
                .map(RefurbishmentJob::getId)
                .collect(Collectors.toSet());

        List<RefurbishmentAttempt> attempts =
                attemptRepository.findAll()
                        .stream()
                        .filter(attempt ->
                                attempt.getRefurbishmentJob() != null
                                        && jobIds.contains(
                                        attempt.getRefurbishmentJob().getId()
                                ))
                        .toList();

        return generateReport(jobs, attempts);
    }

    private RefurbishmentReportResponse generateReport(
            List<RefurbishmentJob> jobs,
            List<RefurbishmentAttempt> attempts) {

        RefurbishmentReportResponse response =
                new RefurbishmentReportResponse();

        long totalJobs = jobs.size();

        long pendingJobs = countByStatus(
                jobs, RefurbishmentStatus.PENDING);

        long inProgressJobs = countByStatus(
                jobs, RefurbishmentStatus.IN_PROGRESS);

        long completedJobs = countByStatus(
                jobs, RefurbishmentStatus.COMPLETED);

        long failedJobs = countByStatus(
                jobs, RefurbishmentStatus.FAILED);

        long cancelledJobs = countByStatus(
                jobs, RefurbishmentStatus.CANCELLED);

        long totalAttempts = attempts.size();

        long retryCount = attempts.stream()
                .filter(attempt ->
                        attempt.getAttemptNumber() != null
                                && attempt.getAttemptNumber() > 1)
                .count();

        long terminalJobs = completedJobs + failedJobs + cancelledJobs;

        double successRate = terminalJobs == 0
                ? 0.0
                : (completedJobs * 100.0) / terminalJobs;

        double failureRate = terminalJobs == 0
                ? 0.0
                : (failedJobs * 100.0) / terminalJobs;

        Map<String, Long> gradeWiseCount = new LinkedHashMap<>();

        for (RefurbishmentGrade grade : RefurbishmentGrade.values()) {

            long count = jobs.stream()
                    .filter(job ->
                            job.getStatus() == RefurbishmentStatus.COMPLETED
                                    && job.getGrade() == grade)
                    .count();

            gradeWiseCount.put(grade.name(), count);
        }

        response.setTotalJobs(totalJobs);
        response.setPendingJobs(pendingJobs);
        response.setInProgressJobs(inProgressJobs);
        response.setCompletedJobs(completedJobs);
        response.setFailedJobs(failedJobs);
        response.setCancelledJobs(cancelledJobs);

        response.setTotalAttempts(totalAttempts);
        response.setRetryCount(retryCount);

        response.setSuccessRate(successRate);
        response.setFailureRate(failureRate);

        response.setGradeWiseCount(gradeWiseCount);

        return response;
    }

    private long countByStatus(
            List<RefurbishmentJob> jobs,
            RefurbishmentStatus status) {

        return jobs.stream()
                .filter(job -> job.getStatus() == status)
                .count();
    }
}
