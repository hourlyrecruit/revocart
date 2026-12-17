package com.revocart.operations.service;

import com.revocart.operations.dto.request.RescheduleRequest;
import com.revocart.operations.dto.request.UpdateStatusRequest;
import com.revocart.operations.dto.request.UpsertAppointmentRequest;
import com.revocart.operations.dto.response.AppointmentResponse;
import com.revocart.operations.dto.response.AppointmentSummary;
import com.revocart.operations.dto.response.PageResponse;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

public interface AppointmentService {

    public AppointmentResponse upsertInternal(UpsertAppointmentRequest request);

    public AppointmentResponse getInternal(UUID id);

    public AppointmentResponse getByRequestInternal(UUID sellingRequestId);

    public PageResponse<AppointmentSummary> listAdmin(String status, UUID storeId, LocalDate from, LocalDate to,
                                                          String query, int page, int size);

    public AppointmentResponse getAdmin(UUID id);

    public AppointmentResponse rescheduleAdmin(UUID actorId, UUID id, RescheduleRequest request);

    public AppointmentResponse updateStatusAdmin(UUID actorId, UUID id, UpdateStatusRequest request);

    public void cancelByRequestInternal(UUID sellingRequestId, String reason, UUID actorId, String actorRole);

    public Map<String, Object> stats();

    public AppointmentResponse rescheduleInternal(UUID id, RescheduleRequest request, boolean calledFromAcquisition);

}
