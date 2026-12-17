
package com.revocart.inventoryrefurb.service;

import com.revocart.inventoryrefurb.dto.response.RefurbishmentReportResponse;

import java.time.Instant;

public interface RefurbishmentReportService {

    // Retrieve overall refurbishment statistics
    RefurbishmentReportResponse getOverallReport();

    // Retrieve refurbishment statistics within a date range
    RefurbishmentReportResponse getReportByDateRange(
            Instant startDate,
            Instant endDate
    );
}
