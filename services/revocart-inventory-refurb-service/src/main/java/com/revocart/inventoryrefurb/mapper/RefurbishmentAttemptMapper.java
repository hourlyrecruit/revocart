
package com.revocart.inventoryrefurb.mapper;

import com.revocart.inventoryrefurb.dto.response.RefurbishmentAttemptResponse;
import com.revocart.inventoryrefurb.entity.RefurbishmentAttempt;

public final class RefurbishmentAttemptMapper {

    private RefurbishmentAttemptMapper() {
    }

    public static RefurbishmentAttemptResponse toResponse(
            RefurbishmentAttempt attempt) {

        if (attempt == null) {
            return null;
        }

        RefurbishmentAttemptResponse response =
                new RefurbishmentAttemptResponse();

        response.setId(attempt.getId());

        if (attempt.getRefurbishmentJob() != null) {
            response.setRefurbishmentJobId(
                    attempt.getRefurbishmentJob().getId()
            );
        }

        response.setAttemptNumber(attempt.getAttemptNumber());
        response.setStatus(attempt.getStatus());
        response.setTechnicianName(attempt.getTechnicianName());
        response.setReason(attempt.getReason());
        response.setGrade(attempt.getGrade());
        response.setRepairNotes(attempt.getRepairNotes());
        response.setInspectionNotes(attempt.getInspectionNotes());
        response.setStartedAt(attempt.getStartedAt());
        response.setCompletedAt(attempt.getCompletedAt());
        response.setCreatedAt(attempt.getCreatedAt());
        response.setUpdatedAt(attempt.getUpdatedAt());

        return response;
    }
}
