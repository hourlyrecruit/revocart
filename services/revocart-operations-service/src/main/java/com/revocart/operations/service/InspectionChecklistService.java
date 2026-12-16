package com.revocart.operations.service;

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

@Service
public class InspectionChecklistService {

    private static final Set<String> RESPONSE_TYPES = Set.of("BOOLEAN", "TEXT", "NUMBER", "SELECT");
    private static final Set<String> OUTCOMES = Set.of("PASSED", "FAILED", "NEEDS_FURTHER_REVIEW");

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public InspectionChecklistService(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public ChecklistResponse createChecklist(UUID actorId, ChecklistRequest request) {
        if (request == null || request.categoryId() == null || isBlank(request.name())
                || request.items() == null || request.items().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Category, checklist name and at least one item are required.");
        }
        Integer current = jdbc.queryForObject(
                "SELECT COALESCE(MAX(version), 0) FROM inspection_checklists WHERE category_id = ?",
                Integer.class, request.categoryId());
        int version = (current == null ? 0 : current) + 1;
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO inspection_checklists (id, category_id, version, name, active, created_by, created_at)
                VALUES (?, ?, ?, ?, TRUE, ?, NOW())
                """, id, request.categoryId(), version, request.name().trim(), actorId);
        Set<String> keys = new java.util.HashSet<>();
        int order = 0;
        for (ChecklistItemRequest item : request.items()) {
            if (item == null || isBlank(item.itemKey()) || isBlank(item.label())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                        "Checklist item key and label are required.");
            }
            String key = item.itemKey().trim();
            if (!keys.add(key)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "DUPLICATE_CHECKLIST_ITEM",
                        "Checklist item keys must be unique: " + key);
            }
            String type = item.responseType() == null || item.responseType().isBlank()
                    ? "BOOLEAN" : item.responseType().trim().toUpperCase(Locale.ROOT);
            if (!RESPONSE_TYPES.contains(type)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_RESPONSE_TYPE",
                        "Response type must be BOOLEAN, TEXT, NUMBER or SELECT.");
            }
            if ("SELECT".equals(type) && (item.options() == null || item.options().isEmpty())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                        "SELECT checklist items require options.");
            }
            jdbc.update("""
                    INSERT INTO inspection_checklist_items (id, checklist_id, item_key, label, description,
                        response_type, options, required, display_order)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, UUID.randomUUID(), id, key, item.label().trim(), blankToNull(item.description()),
                    type, item.options() == null ? null : toJson(item.options()),
                    item.required() == null || item.required(), item.displayOrder() == null ? order : item.displayOrder());
            order++;
        }
        return getChecklist(id);
    }

    @Transactional
    public ChecklistResponse setChecklistActive(UUID actorId, UUID checklistId, boolean active) {
        getChecklist(checklistId);
        jdbc.update("UPDATE inspection_checklists SET active = ? WHERE id = ?", active, checklistId);
        return getChecklist(checklistId);
    }

    @Transactional(readOnly = true)
    public List<ChecklistResponse> listChecklists(UUID categoryId) {
        if (categoryId != null) {
            return jdbc.query("""
                    SELECT * FROM inspection_checklists WHERE category_id = ? ORDER BY version DESC
                    """, (rs, n) -> mapChecklist(rs), categoryId).stream().map(this::withItems).toList();
        }
        return jdbc.query("SELECT * FROM inspection_checklists ORDER BY category_id, version DESC",
                (rs, n) -> mapChecklist(rs)).stream().map(this::withItems).toList();
    }

    @Transactional(readOnly = true)
    public ChecklistResponse getChecklist(UUID checklistId) {
        List<ChecklistResponse> rows = jdbc.query("SELECT * FROM inspection_checklists WHERE id = ?",
                (rs, n) -> mapChecklist(rs), checklistId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CHECKLIST_NOT_FOUND", "Inspection checklist was not found.");
        }
        return withItems(rows.get(0));
    }

    @Transactional(readOnly = true)
    public ChecklistResponse getActiveChecklist(UUID categoryId) {
        List<ChecklistResponse> rows = jdbc.query("""
                SELECT * FROM inspection_checklists WHERE category_id = ? AND active = TRUE
                ORDER BY version DESC LIMIT 1
                """, (rs, n) -> mapChecklist(rs), categoryId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CHECKLIST_NOT_FOUND",
                    "No active inspection checklist exists for this category.");
        }
        return withItems(rows.get(0));
    }

    @Transactional
    public InspectionResponse recordInspection(UUID actorId, UUID sellingRequestId, InspectionSubmission request) {
        if (request == null || request.checklistId() == null || isBlank(request.outcome())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Checklist and inspection outcome are required.");
        }
        Long requestExists = jdbc.queryForObject("SELECT COUNT(*) FROM selling_requests WHERE id = ?",
                Long.class, sellingRequestId);
        if (requestExists == null || requestExists == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "SELLING_REQUEST_NOT_FOUND", "Selling request was not found.");
        }
        String outcome = request.outcome().trim().toUpperCase(Locale.ROOT);
        if (!OUTCOMES.contains(outcome)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_INSPECTION_OUTCOME",
                    "Outcome must be PASSED, FAILED or NEEDS_FURTHER_REVIEW.");
        }
        ChecklistResponse checklist = getChecklist(request.checklistId());
        if (!checklist.active()) {
            throw new ApiException(HttpStatus.CONFLICT, "CHECKLIST_INACTIVE", "Inspection checklist is not active.");
        }
        Map<String, Object> responses = request.responses() == null ? Map.of() : request.responses();
        for (ChecklistItemResponse item : checklist.items()) {
            if (!item.required()) {
                continue;
            }
            Object value = responses.get(item.itemKey());
            if (value == null || String.valueOf(value).isBlank()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "CHECKLIST_RESPONSE_REQUIRED",
                        "Required checklist item '" + item.label() + "' needs a response.");
            }
            if ("BOOLEAN".equals(item.responseType()) && !(value instanceof Boolean)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CHECKLIST_RESPONSE",
                        "Checklist item '" + item.label() + "' expects a boolean response.");
            }
            if ("NUMBER".equals(item.responseType()) && !(value instanceof Number)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CHECKLIST_RESPONSE",
                        "Checklist item '" + item.label() + "' expects a numeric response.");
            }
            if ("SELECT".equals(item.responseType()) && item.options() != null
                    && !item.options().contains(String.valueOf(value))) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CHECKLIST_RESPONSE",
                        "Checklist item '" + item.label() + "' response is not an allowed option.");
            }
        }
        UUID id = UUID.randomUUID();
        String responsesJson = toJson(responses);
        jdbc.update("""
                INSERT INTO acquisition_inspections (id, selling_request_id, checklist_id, checklist_version,
                    outcome, findings, responses, inspector_id, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, NOW())
                """, id, sellingRequestId, checklist.id(), checklist.version(), outcome,
                blankToNull(request.findings()), responsesJson, actorId);
        jdbc.update("""
                UPDATE selling_requests SET inspection_result = ?, inspection_findings = ?,
                    inspection_completed_at = COALESCE(inspection_completed_at, NOW()),
                    inspected_by = COALESCE(inspected_by, ?), updated_at = NOW()
                WHERE id = ?
                """, outcome, blankToNull(request.findings()), actorId, sellingRequestId);
        return getInspection(id);
    }

    @Transactional(readOnly = true)
    public List<InspectionResponse> listInspections(UUID sellingRequestId) {
        return jdbc.query("""
                SELECT * FROM acquisition_inspections WHERE selling_request_id = ? ORDER BY created_at DESC
                """, (rs, n) -> mapInspection(rs), sellingRequestId);
    }

    @Transactional(readOnly = true)
    public InspectionResponse getInspection(UUID id) {
        List<InspectionResponse> rows = jdbc.query("SELECT * FROM acquisition_inspections WHERE id = ?",
                (rs, n) -> mapInspection(rs), id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "INSPECTION_NOT_FOUND", "Acquisition inspection was not found.");
        }
        return rows.get(0);
    }

    private ChecklistResponse withItems(ChecklistResponse checklist) {
        List<ChecklistItemResponse> items = jdbc.query("""
                SELECT * FROM inspection_checklist_items WHERE checklist_id = ? ORDER BY display_order, label
                """, (rs, n) -> new ChecklistItemResponse(rs.getObject("id", UUID.class),
                rs.getString("item_key"), rs.getString("label"), rs.getString("description"),
                rs.getString("response_type"), parseStringList(rs.getString("options")),
                rs.getBoolean("required"), rs.getInt("display_order")), checklist.id());
        return new ChecklistResponse(checklist.id(), checklist.categoryId(), checklist.version(), checklist.name(),
                checklist.active(), checklist.createdBy(), checklist.createdAt(), items);
    }

    private ChecklistResponse mapChecklist(ResultSet rs) throws SQLException {
        return new ChecklistResponse(rs.getObject("id", UUID.class), rs.getObject("category_id", UUID.class),
                rs.getInt("version"), rs.getString("name"), rs.getBoolean("active"),
                rs.getObject("created_by", UUID.class), toInstant(rs.getTimestamp("created_at")), List.of());
    }

    private InspectionResponse mapInspection(ResultSet rs) throws SQLException {
        return new InspectionResponse(rs.getObject("id", UUID.class),
                rs.getObject("selling_request_id", UUID.class), rs.getObject("checklist_id", UUID.class),
                rs.getInt("checklist_version"), rs.getString("outcome"), rs.getString("findings"),
                parseMap(rs.getString("responses")), rs.getObject("inspector_id", UUID.class),
                toInstant(rs.getTimestamp("created_at")));
    }

    @SuppressWarnings("unchecked")
    private List<String> parseStringList(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            Object value = objectMapper.readValue(json, List.class);
            return value instanceof List<?> list ? list.stream().map(String::valueOf).toList() : List.of();
        } catch (RuntimeException ex) {
            return List.of();
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parseMap(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            Object value = objectMapper.readValue(json, Map.class);
            return value instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
        } catch (RuntimeException ex) {
            return Map.of();
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (RuntimeException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Checklist JSON is invalid.");
        }
    }

    private Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    public record ChecklistItemRequest(String itemKey, String label, String description, String responseType,
                                       List<String> options, Boolean required, Integer displayOrder) {
    }

    public record ChecklistRequest(UUID categoryId, String name, List<ChecklistItemRequest> items) {
    }

    public record ChecklistItemResponse(UUID id, String itemKey, String label, String description,
                                        String responseType, List<String> options, boolean required,
                                        int displayOrder) {
    }

    public record ChecklistResponse(UUID id, UUID categoryId, int version, String name, boolean active,
                                    UUID createdBy, Instant createdAt, List<ChecklistItemResponse> items) {
    }

    public record InspectionSubmission(UUID checklistId, String outcome, String findings,
                                       Map<String, Object> responses) {
    }

    public record InspectionResponse(UUID id, UUID sellingRequestId, UUID checklistId, int checklistVersion,
                                     String outcome, String findings, Map<String, Object> responses,
                                     UUID inspectorId, Instant createdAt) {
    }
}
