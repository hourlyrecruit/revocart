package com.revocart.operations.repository;

import com.revocart.operations.dto.request.ChecklistItemRequest;
import com.revocart.operations.dto.request.ChecklistRequest;
import com.revocart.operations.dto.response.ChecklistItemResponse;
import com.revocart.operations.dto.response.ChecklistResponse;
import com.revocart.operations.dto.response.InspectionResponse;
import com.revocart.operations.dto.response.InspectionSubmission;
import com.revocart.operations.exception.ApiException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.Tuple;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class InspectionChecklistRepository {

    private static final Set<String> RESPONSE_TYPES = Set.of("BOOLEAN", "TEXT", "NUMBER", "SELECT");
    private static final Set<String> OUTCOMES = Set.of("PASSED", "FAILED", "NEEDS_FURTHER_REVIEW");

    private final EntityManager em;
    private final ObjectMapper objectMapper;
    private final SellingRequestJpaRepository sellingRequestRepository;

    public InspectionChecklistRepository(EntityManager em, ObjectMapper objectMapper,
                                        SellingRequestJpaRepository sellingRequestRepository) {
        this.em = em;
        this.objectMapper = objectMapper;
        this.sellingRequestRepository = sellingRequestRepository;
    }

    @Transactional
    public ChecklistResponse createChecklist(UUID actorId, ChecklistRequest request) {
        if (request == null || request.categoryId() == null || isBlank(request.name())
                || request.items() == null || request.items().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Category, checklist name and at least one item are required.");
        }
        Integer current = singleInt("SELECT COALESCE(MAX(version), 0) FROM inspection_checklists WHERE category_id = ?",
                request.categoryId());
        int version = (current == null ? 0 : current) + 1;
        UUID id = UUID.randomUUID();
        em.createNativeQuery("""
                INSERT INTO inspection_checklists (id, category_id, version, name, active, created_by, created_at)
                VALUES (?, ?, ?, ?, TRUE, ?, NOW())
                """)
                .setParameter(1, id).setParameter(2, request.categoryId()).setParameter(3, version)
                .setParameter(4, request.name().trim()).setParameter(5, actorId).executeUpdate();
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
            em.createNativeQuery("""
                    INSERT INTO inspection_checklist_items (id, checklist_id, item_key, label, description,
                        response_type, options, required, display_order)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """)
                    .setParameter(1, UUID.randomUUID()).setParameter(2, id).setParameter(3, key)
                    .setParameter(4, item.label().trim()).setParameter(5, blankToNull(item.description()))
                    .setParameter(6, type).setParameter(7, item.options() == null ? null : toJson(item.options()))
                    .setParameter(8, item.required() == null || item.required())
                    .setParameter(9, item.displayOrder() == null ? order : item.displayOrder())
                    .executeUpdate();
            order++;
        }
        return getChecklist(id);
    }

    @Transactional
    public ChecklistResponse setChecklistActive(UUID actorId, UUID checklistId, boolean active) {
        getChecklist(checklistId);
        em.createNativeQuery("UPDATE inspection_checklists SET active = ? WHERE id = ?")
                .setParameter(1, active).setParameter(2, checklistId).executeUpdate();
        return getChecklist(checklistId);
    }

    @Transactional(readOnly = true)
    public List<ChecklistResponse> listChecklists(UUID categoryId) {
        List<Tuple> rows;
        if (categoryId != null) {
            rows = queryTuples("SELECT * FROM inspection_checklists WHERE category_id = ? ORDER BY version DESC", categoryId);
        } else {
            rows = queryTuples("SELECT * FROM inspection_checklists ORDER BY category_id, version DESC");
        }
        List<ChecklistResponse> result = new ArrayList<>();
        for (Tuple t : rows) {
            ChecklistResponse base = mapChecklist(t);
            result.add(withItems(base));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public ChecklistResponse getChecklist(UUID checklistId) {
        List<Tuple> rows = queryTuples("SELECT * FROM inspection_checklists WHERE id = ?", checklistId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CHECKLIST_NOT_FOUND", "Inspection checklist was not found.");
        }
        return withItems(mapChecklist(rows.get(0)));
    }

    @Transactional(readOnly = true)
    public ChecklistResponse getActiveChecklist(UUID categoryId) {
        List<Tuple> rows = queryTuples("""
                SELECT * FROM inspection_checklists WHERE category_id = ? AND active = TRUE
                ORDER BY version DESC LIMIT 1
                """, categoryId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CHECKLIST_NOT_FOUND",
                    "No active inspection checklist exists for this category.");
        }
        return withItems(mapChecklist(rows.get(0)));
    }

    @Transactional
    public InspectionResponse recordInspection(UUID actorId, UUID sellingRequestId, InspectionSubmission request) {
        if (request == null || request.checklistId() == null || isBlank(request.outcome())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Checklist and inspection outcome are required.");
        }
        if (!sellingRequestRepository.existsById(sellingRequestId)) {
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
        em.createNativeQuery("""
                INSERT INTO acquisition_inspections (id, selling_request_id, checklist_id, checklist_version,
                    outcome, findings, responses, inspector_id, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, NOW())
                """)
                .setParameter(1, id).setParameter(2, sellingRequestId).setParameter(3, checklist.id())
                .setParameter(4, checklist.version()).setParameter(5, outcome)
                .setParameter(6, blankToNull(request.findings())).setParameter(7, responsesJson)
                .setParameter(8, actorId).executeUpdate();
        em.createNativeQuery("""
                UPDATE selling_requests SET inspection_result = ?, inspection_findings = ?,
                    inspection_completed_at = COALESCE(inspection_completed_at, NOW()),
                    inspected_by = COALESCE(inspected_by, ?), updated_at = NOW()
                WHERE id = ?
                """)
                .setParameter(1, outcome).setParameter(2, blankToNull(request.findings()))
                .setParameter(3, actorId).setParameter(4, sellingRequestId).executeUpdate();
        return getInspection(id);
    }

    @Transactional(readOnly = true)
    public List<InspectionResponse> listInspections(UUID sellingRequestId) {
        List<Tuple> rows = queryTuples("SELECT * FROM acquisition_inspections WHERE selling_request_id = ? ORDER BY created_at DESC",
                sellingRequestId);
        List<InspectionResponse> result = new ArrayList<>();
        for (Tuple t : rows) result.add(mapInspection(t));
        return result;
    }

    @Transactional(readOnly = true)
    public InspectionResponse getInspection(UUID id) {
        List<Tuple> rows = queryTuples("SELECT * FROM acquisition_inspections WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "INSPECTION_NOT_FOUND", "Acquisition inspection was not found.");
        }
        return mapInspection(rows.get(0));
    }

    private ChecklistResponse withItems(ChecklistResponse checklist) {
        List<Tuple> rows = queryTuples("SELECT * FROM inspection_checklist_items WHERE checklist_id = ? ORDER BY display_order, label",
                checklist.id());
        List<ChecklistItemResponse> items = new ArrayList<>();
        for (Tuple t : rows) {
            items.add(new ChecklistItemResponse(
                    t.get("id", UUID.class), t.get("item_key", String.class),
                    t.get("label", String.class), t.get("description", String.class),
                    t.get("response_type", String.class), parseStringList(t.get("options", String.class)),
                    Boolean.TRUE.equals(t.get("required")), ((Number) t.get("display_order")).intValue()));
        }
        return new ChecklistResponse(checklist.id(), checklist.categoryId(), checklist.version(), checklist.name(),
                checklist.active(), checklist.createdBy(), checklist.createdAt(), items);
    }

    private ChecklistResponse mapChecklist(Tuple t) {
        return new ChecklistResponse(t.get("id", UUID.class), t.get("category_id", UUID.class),
                ((Number) t.get("version")).intValue(), t.get("name", String.class),
                Boolean.TRUE.equals(t.get("active")), t.get("created_by", UUID.class),
                toInstant(t.get("created_at")), List.of());
    }

    private InspectionResponse mapInspection(Tuple t) {
        return new InspectionResponse(t.get("id", UUID.class),
                t.get("selling_request_id", UUID.class), t.get("checklist_id", UUID.class),
                ((Number) t.get("checklist_version")).intValue(), t.get("outcome", String.class),
                t.get("findings", String.class), parseMap(t.get("responses", String.class)),
                t.get("inspector_id", UUID.class), toInstant(t.get("created_at")));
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

    private Instant toInstant(Object value) {
        if (value == null) return null;
        if (value instanceof Instant i) return i;
        if (value instanceof Timestamp ts) return ts.toInstant();
        if (value instanceof java.time.OffsetDateTime odt) return odt.toInstant();
        return null;
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private int singleInt(String sql, Object... params) {
        Query q = em.createNativeQuery(sql);
        for (int i = 0; i < params.length; i++) q.setParameter(i + 1, params[i]);
        Object c = q.getSingleResult();
        return c == null ? 0 : ((Number) c).intValue();
    }

    @SuppressWarnings("unchecked")
    private List<Tuple> queryTuples(String sql, Object... params) {
        Query q = em.createNativeQuery(sql, Tuple.class);
        for (int i = 0; i < params.length; i++) q.setParameter(i + 1, params[i]);
        return q.getResultList();
    }
}
