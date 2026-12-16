package com.revocart.operations.service;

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

public interface InspectionChecklistService {

    public ChecklistResponse createChecklist(UUID actorId, ChecklistRequest request);

    public ChecklistResponse setChecklistActive(UUID actorId, UUID checklistId, boolean active);

    public List<ChecklistResponse> listChecklists(UUID categoryId);

    public ChecklistResponse getChecklist(UUID checklistId);

    public ChecklistResponse getActiveChecklist(UUID categoryId);

    public InspectionResponse recordInspection(UUID actorId, UUID sellingRequestId, InspectionSubmission request);

    public List<InspectionResponse> listInspections(UUID sellingRequestId);

    public InspectionResponse getInspection(UUID id);

}
