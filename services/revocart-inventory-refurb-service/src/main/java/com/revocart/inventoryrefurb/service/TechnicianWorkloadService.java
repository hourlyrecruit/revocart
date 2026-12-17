
package com.revocart.inventoryrefurb.service;

import com.revocart.inventoryrefurb.dto.response.TechnicianWorkloadResponse;

import java.util.List;

public interface TechnicianWorkloadService {

    List<TechnicianWorkloadResponse> getAllTechnicianWorkloads();

    TechnicianWorkloadResponse getTechnicianWorkload(String technicianName);
}
