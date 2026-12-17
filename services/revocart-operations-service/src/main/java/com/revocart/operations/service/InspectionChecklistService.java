package com.revocart.operations.service;

import com.revocart.operations.dto.request.ChecklistRequest;
import com.revocart.operations.dto.response.ChecklistResponse;
import com.revocart.operations.dto.response.InspectionResponse;
import com.revocart.operations.dto.response.InspectionSubmission;
import java.util.List;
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
