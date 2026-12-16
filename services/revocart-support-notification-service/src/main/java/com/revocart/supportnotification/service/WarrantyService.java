package com.revocart.supportnotification.service;

import com.revocart.supportnotification.dto.request.AppointmentRequest;
import com.revocart.supportnotification.dto.request.CostRequest;
import com.revocart.supportnotification.dto.request.CreateClaimRequest;
import com.revocart.supportnotification.dto.request.EntitlementRequest;
import com.revocart.supportnotification.dto.request.InspectionRequest;
import com.revocart.supportnotification.dto.request.PolicyRequest;
import com.revocart.supportnotification.dto.request.ResolutionRequest;
import com.revocart.supportnotification.dto.response.ClaimDetail;
import com.revocart.supportnotification.dto.response.EntitlementResponse;
import com.revocart.supportnotification.dto.response.PolicyResponse;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface WarrantyService {

    PolicyResponse createPolicy(UUID actorId, PolicyRequest request);

    PolicyResponse setPolicyActive(UUID actorId, UUID policyId, boolean active);

    List<PolicyResponse> listPolicies(UUID categoryId);

    PolicyResponse getPolicy(UUID id);

    PolicyResponse effectivePolicy(UUID categoryId, String date);

    EntitlementResponse createEntitlementInternal(EntitlementRequest request);

    List<EntitlementResponse> listOwnEntitlements(UUID userId);

    ClaimDetail createClaim(UUID userId, CreateClaimRequest request);

    Map<String, Object> listOwnClaims(UUID userId, int page, int size);

    ClaimDetail getOwnClaim(UUID userId, UUID claimId);

    Map<String, Object> listAdminClaims(String status, int page, int size);

    ClaimDetail getAdminClaim(UUID claimId);

    ClaimDetail scheduleAppointment(UUID actorId, UUID claimId, AppointmentRequest request);

    ClaimDetail resolveClaim(UUID actorId, UUID claimId, ResolutionRequest request);

    ClaimDetail updateAdditionalCharge(UUID actorId, UUID claimId, String status);

    ClaimDetail processRefund(UUID actorId, UUID claimId);

    ClaimDetail closeClaim(UUID actorId, UUID claimId);


    ClaimDetail recordInspection(UUID actorId, UUID claimId, InspectionRequest request);

    ClaimDetail recordCost(UUID actorId, UUID claimId, CostRequest request);

    Map<String, Object> report(String from, String to);
}
