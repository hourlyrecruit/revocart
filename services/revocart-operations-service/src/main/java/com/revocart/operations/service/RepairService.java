package com.revocart.operations.service;

import com.revocart.operations.dto.request.RepairBookingRequest;
import com.revocart.operations.dto.response.RepairBookingResponse;

import java.util.List;
import java.util.UUID;

public interface RepairService {
    RepairBookingResponse book(UUID userId, RepairBookingRequest request);
    List<RepairBookingResponse> listMine(UUID userId);
    List<RepairBookingResponse> listAll();
    RepairBookingResponse estimate(UUID userId, UUID id, boolean approved);
    RepairBookingResponse updateStatus(UUID id, String status);
}