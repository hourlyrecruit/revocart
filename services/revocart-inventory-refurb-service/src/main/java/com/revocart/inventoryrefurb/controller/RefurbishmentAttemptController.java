
package com.revocart.inventoryrefurb.controller;

import com.revocart.inventoryrefurb.dto.response.RefurbishmentAttemptResponse;
import com.revocart.inventoryrefurb.entity.RefurbishmentStatus;
import com.revocart.inventoryrefurb.service.RefurbishmentAttemptService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/inventory/refurbishment-attempts")
@Tag(
        name = "Refurbishment Attempt Management",
        description = "APIs for retrieving refurbishment attempt history"
)
public class RefurbishmentAttemptController {

    private final RefurbishmentAttemptService attemptService;

    public RefurbishmentAttemptController(
            RefurbishmentAttemptService attemptService) {
        this.attemptService = attemptService;
    }

    @GetMapping("/job/{jobId}")
    @Operation(
            summary = "Get refurbishment attempts by job",
            description = "Retrieves all attempts associated with a refurbishment job."
    )
    public ResponseEntity<List<RefurbishmentAttemptResponse>> getAttemptsByJobId(
            @PathVariable Long jobId) {

        return ResponseEntity.ok(
                attemptService.getAttemptsByJobId(jobId)
        );
    }

    @GetMapping("/status/{status}")
    @Operation(
            summary = "Get refurbishment attempts by status",
            description = "Retrieves refurbishment attempts filtered by status."
    )
    public ResponseEntity<List<RefurbishmentAttemptResponse>> getAttemptsByStatus(
            @PathVariable RefurbishmentStatus status) {

        return ResponseEntity.ok(
                attemptService.getAttemptsByStatus(status)
        );
    }

    @GetMapping("/job/{jobId}/status/{status}")
    @Operation(
            summary = "Get job attempts by status",
            description = "Retrieves attempts for a specific refurbishment job and status."
    )
    public ResponseEntity<List<RefurbishmentAttemptResponse>>
    getAttemptsByJobIdAndStatus(
            @PathVariable Long jobId,
            @PathVariable RefurbishmentStatus status) {

        return ResponseEntity.ok(
                attemptService.getAttemptsByJobIdAndStatus(jobId, status)
        );
    }

    @GetMapping("/{attemptId}")
    @Operation(
            summary = "Get refurbishment attempt by ID",
            description = "Retrieves an individual refurbishment attempt."
    )
    public ResponseEntity<RefurbishmentAttemptResponse> getAttemptById(
            @PathVariable Long attemptId) {

        return ResponseEntity.ok(
                attemptService.getAttemptById(attemptId)
        );
    }

    @GetMapping("/job/{jobId}/latest")
    @Operation(
            summary = "Get latest refurbishment attempt",
            description = "Retrieves the most recent attempt for a refurbishment job."
    )
    public ResponseEntity<RefurbishmentAttemptResponse> getLatestAttemptByJobId(
            @PathVariable Long jobId) {

        return ResponseEntity.ok(
                attemptService.getLatestAttemptByJobId(jobId)
        );
    }
}
