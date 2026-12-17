
package com.revocart.inventoryrefurb.controller;

import com.revocart.inventoryrefurb.dto.response.TechnicianWorkloadResponse;
import com.revocart.inventoryrefurb.service.TechnicianWorkloadService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/inventory/refurbishments/technicians")
@Tag(
        name = "Technician Workload",
        description = "Technician-wise refurbishment workload and performance reports"
)
public class TechnicianWorkloadController {

    private final TechnicianWorkloadService workloadService;

    public TechnicianWorkloadController(
            TechnicianWorkloadService workloadService) {
        this.workloadService = workloadService;
    }

    @GetMapping("/workload")
    @Operation(
            summary = "Get all technician workloads",
            description = "Returns refurbishment job counts and attempt statistics "
                    + "grouped by technician"
    )
    public ResponseEntity<List<TechnicianWorkloadResponse>>
    getAllTechnicianWorkloads() {

        return ResponseEntity.ok(
                workloadService.getAllTechnicianWorkloads()
        );
    }

    @GetMapping("/{technicianName}/workload")
    @Operation(
            summary = "Get workload for a specific technician",
            description = "Returns job and attempt statistics for the specified technician"
    )
    public ResponseEntity<TechnicianWorkloadResponse> getTechnicianWorkload(
            @PathVariable String technicianName) {

        return ResponseEntity.ok(
                workloadService.getTechnicianWorkload(technicianName)
        );
    }
}
