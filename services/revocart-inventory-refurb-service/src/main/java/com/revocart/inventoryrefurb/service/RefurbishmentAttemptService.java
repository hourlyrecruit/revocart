
package com.revocart.inventoryrefurb.service;

import com.revocart.inventoryrefurb.dto.response.RefurbishmentAttemptResponse;
import com.revocart.inventoryrefurb.entity.RefurbishmentStatus;

import java.util.List;

public interface RefurbishmentAttemptService {

    List<RefurbishmentAttemptResponse> getAttemptsByJobId(Long jobId);

    RefurbishmentAttemptResponse getAttemptById(Long attemptId);

    RefurbishmentAttemptResponse getLatestAttemptByJobId(Long jobId);

    List<RefurbishmentAttemptResponse> getAttemptsByStatus(
            RefurbishmentStatus status
    );

    List<RefurbishmentAttemptResponse> getAttemptsByJobIdAndStatus(
            Long jobId,
            RefurbishmentStatus status
    );
}
