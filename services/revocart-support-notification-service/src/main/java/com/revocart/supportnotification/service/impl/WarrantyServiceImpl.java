package com.revocart.supportnotification.service.impl;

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
import com.revocart.supportnotification.repository.WarrantyRepository;
import com.revocart.supportnotification.service.WarrantyService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class WarrantyServiceImpl implements WarrantyService {

    private final WarrantyRepository repository;

    public WarrantyServiceImpl(WarrantyRepository repository) {
        this.repository = repository;
    }

    @Override
    public PolicyResponse createPolicy(UUID actorId, PolicyRequest request) {
        return repository.createPolicy(actorId, request);
    }

    @Override
    public PolicyResponse setPolicyActive(UUID actorId, UUID policyId, boolean active) {
        return repository.setPolicyActive(actorId, policyId, active);
    }

    @Override
    public List<PolicyResponse> listPolicies(UUID categoryId) {
        return repository.listPolicies(categoryId);
    }

    @Override
    public PolicyResponse getPolicy(UUID id) {
        return repository.getPolicy(id);
    }

    @Override
    public PolicyResponse effectivePolicy(UUID categoryId, String date) {
        return repository.effectivePolicy(categoryId, date);
    }

    @Override
    public EntitlementResponse createEntitlementInternal(EntitlementRequest request) {
        return repository.createEntitlementInternal(request);
    }

    @Override
    public List<EntitlementResponse> listOwnEntitlements(UUID userId) {
        return repository.listOwnEntitlements(userId);
    }

    @Override
    public ClaimDetail createClaim(UUID userId, CreateClaimRequest request) {
        return repository.createClaim(userId, request);
    }

    @Override
    public Map<String, Object> listOwnClaims(UUID userId, int page, int size) {
        return repository.listOwnClaims(userId, page, size);
    }

    @Override
    public ClaimDetail getOwnClaim(UUID userId, UUID claimId) {
        return repository.getOwnClaim(userId, claimId);
    }

    @Override
    public Map<String, Object> listAdminClaims(String status, int page, int size) {
        return repository.listAdminClaims(status, page, size);
    }

    @Override
    public ClaimDetail getAdminClaim(UUID claimId) {
        return repository.getAdminClaim(claimId);
    }

    @Override
    public ClaimDetail scheduleAppointment(UUID actorId, UUID claimId, AppointmentRequest request) {
        return repository.scheduleAppointment(actorId, claimId, request);
    }

    @Override
    public ClaimDetail resolveClaim(UUID actorId, UUID claimId, ResolutionRequest request) {
        return repository.resolveClaim(actorId, claimId, request);
    }

    @Override
    public ClaimDetail updateAdditionalCharge(UUID actorId, UUID claimId, String status) {
        return repository.updateAdditionalCharge(actorId, claimId, status);
    }

    @Override
    public ClaimDetail processRefund(UUID actorId, UUID claimId) {
        return repository.processRefund(actorId, claimId);
    }

    @Override
    public ClaimDetail closeClaim(UUID actorId, UUID claimId) {
        return repository.closeClaim(actorId, claimId);
    }

    @Override
    public ClaimDetail recordInspection(UUID actorId, UUID claimId, InspectionRequest request) {
        return repository.recordInspection(actorId, claimId, request);
    }

    @Override
    public ClaimDetail recordCost(UUID actorId, UUID claimId, CostRequest request) {
        return repository.recordCost(actorId, claimId, request);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> report(String from, String to) {
        return repository.report(from, to);
    }
}
