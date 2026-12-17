
package com.revocart.inventoryrefurb.service;

import com.revocart.inventoryrefurb.dto.response.RefurbishmentSlaResponse;

import java.util.List;

public interface RefurbishmentSlaService {

    List<RefurbishmentSlaResponse> getActiveJobSlaReport(
            long pendingSlaMinutes,
            long inProgressSlaMinutes
    );

    List<RefurbishmentSlaResponse> getOverdueJobs(
            long pendingSlaMinutes,
            long inProgressSlaMinutes
    );
}
