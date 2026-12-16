package com.revocart.operations.service;

import com.revocart.operations.dto.request.RescheduleRequest;
import com.revocart.operations.dto.request.UpdateStatusRequest;
import com.revocart.operations.dto.request.UpsertAppointmentRequest;
import com.revocart.operations.dto.response.AppointmentResponse;
import com.revocart.operations.dto.response.AppointmentSummary;
import com.revocart.operations.dto.response.HistoryResponse;
import com.revocart.operations.dto.response.PageResponse;
import com.revocart.operations.dto.response.StoreResponse;
import com.revocart.operations.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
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
