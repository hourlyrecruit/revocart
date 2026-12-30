package com.revocart.supportnotification.service;

import com.revocart.supportnotification.dto.request.CreateReturnRequest;
import com.revocart.supportnotification.dto.request.DecisionRequest;
import com.revocart.supportnotification.dto.request.InspectionRequest;
import com.revocart.supportnotification.dto.request.ReturnPolicyRequest;
import com.revocart.supportnotification.dto.request.SchedulePickupRequest;
import com.revocart.supportnotification.dto.response.ReturnDetail;
import com.revocart.supportnotification.dto.response.ReturnPolicyResponse;
import com.revocart.supportnotification.dto.response.ReturnSummary;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface ReturnsService {

    ReturnPolicyResponse createPolicy(UUID actorId, ReturnPolicyRequest request);

    ReturnPolicyResponse setPolicyActive(UUID actorId, UUID policyId, boolean active);

    List<ReturnPolicyResponse> listPolicies(UUID categoryId);

    ReturnPolicyResponse getPolicy(UUID id);

    ReturnPolicyResponse getEffectivePolicy(UUID categoryId, String date);

    ReturnDetail createReturn(UUID userId, CreateReturnRequest request);

    Map<String, Object> listOwn(UUID userId, int page, int size);

    Map<String, Object> listAdmin(String status, UUID orderId, int page, int size);

    ReturnDetail getOwn(UUID userId, UUID returnId);

    ReturnDetail getAdmin(UUID returnId);

    ReturnDetail cancelOwn(UUID userId, UUID returnId);

    ReturnDetail schedulePickup(UUID actorId, UUID returnId, SchedulePickupRequest request);

    ReturnDetail markReceived(UUID actorId, UUID returnId, String note);

    ReturnDetail inspect(UUID actorId, UUID returnId, InspectionRequest request);

    ReturnDetail decide(UUID actorId, UUID returnId, DecisionRequest request);

    ReturnDetail processRefund(UUID actorId, UUID returnId);

    boolean applyPaymentRefundCompleted(UUID refundId);
}
