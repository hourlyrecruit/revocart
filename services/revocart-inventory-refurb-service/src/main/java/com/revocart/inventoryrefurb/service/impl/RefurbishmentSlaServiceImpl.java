
package com.revocart.inventoryrefurb.service.impl;

import com.revocart.inventoryrefurb.dto.response.RefurbishmentSlaResponse;
import com.revocart.inventoryrefurb.entity.RefurbishmentJob;
import com.revocart.inventoryrefurb.entity.RefurbishmentStatus;
import com.revocart.inventoryrefurb.repository.RefurbishmentJobRepository;
import com.revocart.inventoryrefurb.service.RefurbishmentSlaService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class RefurbishmentSlaServiceImpl
        implements RefurbishmentSlaService {

    private final RefurbishmentJobRepository jobRepository;

    public RefurbishmentSlaServiceImpl(
            RefurbishmentJobRepository jobRepository) {
        this.jobRepository = jobRepository;
    }

    @Override
    public List<RefurbishmentSlaResponse> getActiveJobSlaReport(
            long pendingSlaMinutes,
            long inProgressSlaMinutes) {

        validateThresholds(pendingSlaMinutes, inProgressSlaMinutes);

        Instant now = Instant.now();

        return jobRepository.findActiveJobsForSlaMonitoring()
                .stream()
                .map(job -> mapToResponse(
                        job,
                        now,
                        pendingSlaMinutes,
                        inProgressSlaMinutes
                ))
                .toList();
    }

    @Override
    public List<RefurbishmentSlaResponse> getOverdueJobs(
            long pendingSlaMinutes,
            long inProgressSlaMinutes) {

        return getActiveJobSlaReport(
                pendingSlaMinutes,
                inProgressSlaMinutes
        )
                .stream()
                .filter(RefurbishmentSlaResponse::isOverdue)
                .toList();
    }

    private RefurbishmentSlaResponse mapToResponse(
            RefurbishmentJob job,
            Instant now,
            long pendingSlaMinutes,
            long inProgressSlaMinutes) {

        Instant startTime;
        long allowedMinutes;

        if (job.getStatus() == RefurbishmentStatus.PENDING) {
            startTime = job.getCreatedAt();
            allowedMinutes = pendingSlaMinutes;
        } else if (job.getStatus() == RefurbishmentStatus.IN_PROGRESS) {
            startTime = job.getStartedAt();
            allowedMinutes = inProgressSlaMinutes;
        } else {
            throw new IllegalArgumentException(
                    "Only active refurbishment jobs can be monitored"
            );
        }

        if (startTime == null) {
            throw new IllegalStateException(
                    "SLA start time is missing for refurbishment job "
                            + job.getId()
            );
        }

        long elapsedMinutes = Math.max(
                0,
                Duration.between(startTime, now).toMinutes()
        );

        long overdueMinutes = Math.max(
                0,
                elapsedMinutes - allowedMinutes
        );

        RefurbishmentSlaResponse response =
                new RefurbishmentSlaResponse();

        response.setJobId(job.getId());

        response.setInventoryUnitId(
                job.getInventoryUnit() != null
                        ? job.getInventoryUnit().getId()
                        : null
        );

        response.setUsedDeviceIntakeId(
                job.getUsedDeviceIntake() != null
                        ? job.getUsedDeviceIntake().getId()
                        : null
        );

        response.setTechnicianName(job.getTechnicianName());
        response.setReason(job.getReason());
        response.setStatus(job.getStatus());

        response.setSlaStartTime(startTime);
        response.setMonitoredAt(now);

        response.setElapsedMinutes(elapsedMinutes);
        response.setAllowedMinutes(allowedMinutes);
        response.setOverdueMinutes(overdueMinutes);
        response.setOverdue(elapsedMinutes > allowedMinutes);

        return response;
    }

    private void validateThresholds(
            long pendingSlaMinutes,
            long inProgressSlaMinutes) {

        if (pendingSlaMinutes <= 0 || inProgressSlaMinutes <= 0) {
            throw new IllegalArgumentException(
                    "SLA thresholds must be greater than zero"
            );
        }
    }
}
