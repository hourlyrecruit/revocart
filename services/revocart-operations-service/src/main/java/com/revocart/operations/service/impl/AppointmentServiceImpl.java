package com.revocart.operations.service.impl;

import com.revocart.operations.service.StoreService;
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

import com.revocart.operations.repository.AppointmentRepository;
import com.revocart.operations.service.AppointmentService;
import org.springframework.stereotype.Service;

@Service
public class AppointmentServiceImpl implements AppointmentService {

    private final AppointmentRepository repository;

    public AppointmentServiceImpl(AppointmentRepository repository) {
        this.repository = repository;
    }

    @Override
    public AppointmentResponse upsertInternal(UpsertAppointmentRequest request) {
            return repository.upsertInternal(request);
        }

    @Override
    public AppointmentResponse getInternal(UUID id) {
            return repository.getInternal(id);
        }

    @Override
    public AppointmentResponse getByRequestInternal(UUID sellingRequestId) {
            return repository.getByRequestInternal(sellingRequestId);
        }

    @Override
    public PageResponse<AppointmentSummary> listAdmin(String status, UUID storeId, LocalDate from, LocalDate to,
                                                          String query, int page, int size) {
            return repository.listAdmin(status, storeId, from, to, query, page, size);
        }

    @Override
    public AppointmentResponse getAdmin(UUID id) {
            return repository.getAdmin(id);
        }

    @Override
    public AppointmentResponse rescheduleAdmin(UUID actorId, UUID id, RescheduleRequest request) {
            return repository.rescheduleAdmin(actorId, id, request);
        }

    @Override
    public AppointmentResponse updateStatusAdmin(UUID actorId, UUID id, UpdateStatusRequest request) {
            return repository.updateStatusAdmin(actorId, id, request);
        }

    @Override
    public void cancelByRequestInternal(UUID sellingRequestId, String reason, UUID actorId, String actorRole) {
            repository.cancelByRequestInternal(sellingRequestId, reason, actorId, actorRole);
        }

    @Override
    public Map<String, Object> stats() {
            return repository.stats();
        }

    @Override
    public AppointmentResponse rescheduleInternal(UUID id, RescheduleRequest request, boolean calledFromAcquisition) {
            return repository.rescheduleInternal(id, request, calledFromAcquisition);
        }

}
