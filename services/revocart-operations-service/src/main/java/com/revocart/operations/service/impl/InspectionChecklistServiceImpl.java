package com.revocart.operations.service.impl;

import com.revocart.operations.dto.request.ChecklistItemRequest;
import com.revocart.operations.dto.request.ChecklistRequest;
import com.revocart.operations.dto.response.ChecklistItemResponse;
import com.revocart.operations.dto.response.ChecklistResponse;
import com.revocart.operations.dto.response.InspectionResponse;
import com.revocart.operations.dto.response.InspectionSubmission;
import com.revocart.operations.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.revocart.operations.repository.InspectionChecklistRepository;
import com.revocart.operations.service.InspectionChecklistService;
import org.springframework.stereotype.Service;

@Service
public class InspectionChecklistServiceImpl implements InspectionChecklistService {

    private final InspectionChecklistRepository repository;

    public InspectionChecklistServiceImpl(InspectionChecklistRepository repository) {
        this.repository = repository;
    }

    @Override
    public ChecklistResponse createChecklist(UUID actorId, ChecklistRequest request) {
            return repository.createChecklist(actorId, request);
        }

    @Override
    public ChecklistResponse setChecklistActive(UUID actorId, UUID checklistId, boolean active) {
            return repository.setChecklistActive(actorId, checklistId, active);
        }

    @Override
    public List<ChecklistResponse> listChecklists(UUID categoryId) {
            return repository.listChecklists(categoryId);
        }

    @Override
    public ChecklistResponse getChecklist(UUID checklistId) {
            return repository.getChecklist(checklistId);
        }

    @Override
    public ChecklistResponse getActiveChecklist(UUID categoryId) {
            return repository.getActiveChecklist(categoryId);
        }

    @Override
    public InspectionResponse recordInspection(UUID actorId, UUID sellingRequestId, InspectionSubmission request) {
            return repository.recordInspection(actorId, sellingRequestId, request);
        }

    @Override
    public List<InspectionResponse> listInspections(UUID sellingRequestId) {
            return repository.listInspections(sellingRequestId);
        }

    @Override
    public InspectionResponse getInspection(UUID id) {
            return repository.getInspection(id);
        }

}
