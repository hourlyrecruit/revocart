
package com.revocart.inventoryrefurb.controller;

import com.revocart.inventoryrefurb.dto.response.RefurbishmentSlaResponse;
import com.revocart.inventoryrefurb.service.RefurbishmentSlaService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/inventory/refurbishments/sla")
@Tag(
        name = "Refurbishment SLA Monitoring",
        description = "Monitor refurbishment job processing times and SLA breaches"
)
public class RefurbishmentSlaController {

    private final RefurbishmentSlaService slaService;

    public RefurbishmentSlaController(
            RefurbishmentSlaService slaService) {
        this.slaService = slaService;
    }

    @GetMapping
    @Operation(
            summary = "Get active refurbishment SLA report",
            description = "Returns active refurbishment jobs with elapsed "
                    + "time and SLA status"
    )
    public ResponseEntity<List<RefurbishmentSlaResponse>> getActiveJobSlaReport(

            @RequestParam(defaultValue = "1440")
            long pendingSlaMinutes,

            @RequestParam(defaultValue = "2880")
            long inProgressSlaMinutes) {

        return ResponseEntity.ok(
                slaService.getActiveJobSlaReport(
                        pendingSlaMinutes,
                        inProgressSlaMinutes
                )
        );
    }

    @GetMapping("/overdue")
    @Operation(
            summary = "Get overdue refurbishment jobs",
            description = "Returns only jobs that have exceeded their SLA threshold"
    )
    public ResponseEntity<List<RefurbishmentSlaResponse>> getOverdueJobs(

            @RequestParam(defaultValue = "1440")
            long pendingSlaMinutes,

            @RequestParam(defaultValue = "2880")
            long inProgressSlaMinutes) {

        return ResponseEntity.ok(
                slaService.getOverdueJobs(
                        pendingSlaMinutes,
                        inProgressSlaMinutes
                )
        );
    }
}
