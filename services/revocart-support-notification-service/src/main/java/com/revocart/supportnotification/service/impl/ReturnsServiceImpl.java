package com.revocart.supportnotification.service.impl;

import com.revocart.supportnotification.dto.request.CreateReturnRequest;
import com.revocart.supportnotification.dto.request.DecisionRequest;
import com.revocart.supportnotification.dto.request.InspectionRequest;
import com.revocart.supportnotification.dto.request.ReturnPolicyRequest;
import com.revocart.supportnotification.dto.request.SchedulePickupRequest;
import com.revocart.supportnotification.dto.response.ReturnDetail;
import com.revocart.supportnotification.dto.response.ReturnPolicyResponse;
import com.revocart.supportnotification.dto.response.ReturnSummary;
import com.revocart.supportnotification.repository.ReturnsRepository;
import com.revocart.supportnotification.service.ReturnsService;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ReturnsServiceImpl implements ReturnsService {

    private final ReturnsRepository repository;

    public ReturnsServiceImpl(ReturnsRepository repository) {
        this.repository = repository;
    }

    @Override
    public ReturnPolicyResponse createPolicy(UUID actorId, ReturnPolicyRequest request) {
        return repository.createPolicy(actorId, request);
    }

    @Override
    public ReturnPolicyResponse setPolicyActive(UUID actorId, UUID policyId, boolean active) {
        return repository.setPolicyActive(actorId, policyId, active);
    }

    @Override
    public List<ReturnPolicyResponse> listPolicies(UUID categoryId) {
        return repository.listPolicies(categoryId);
    }

    @Override
    public ReturnPolicyResponse getPolicy(UUID id) {
        return repository.getPolicy(id);
    }

    @Override
    public ReturnPolicyResponse getEffectivePolicy(UUID categoryId, String date) {
        return repository.getEffectivePolicy(categoryId, date);
    }

    @Override
    public ReturnDetail createReturn(UUID userId, CreateReturnRequest request) {
        return repository.createReturn(userId, request);
    }

    @Override
    public Map<String, Object> listOwn(UUID userId, int page, int size) {
        return repository.listOwn(userId, page, size);
    }

    @Override
    public Map<String, Object> listAdmin(String status, UUID orderId, int page, int size) {
        return repository.listAdmin(status, orderId, page, size);
    }

    @Override
    public ReturnDetail getOwn(UUID userId, UUID returnId) {
        return repository.getOwn(userId, returnId);
    }

    @Override
    public ReturnDetail getAdmin(UUID returnId) {
        return repository.getAdmin(returnId);
    }

    @Override
    public ReturnDetail cancelOwn(UUID userId, UUID returnId) {
        return repository.cancelOwn(userId, returnId);
    }

    @Override
    public ReturnDetail schedulePickup(UUID actorId, UUID returnId, SchedulePickupRequest request) {
        return repository.schedulePickup(actorId, returnId, request);
    }

    @Override
    public ReturnDetail markReceived(UUID actorId, UUID returnId, String note) {
        return repository.markReceived(actorId, returnId, note);
    }

    @Override
    public ReturnDetail inspect(UUID actorId, UUID returnId, InspectionRequest request) {
        return repository.inspect(actorId, returnId, request);
    }

    @Override
    public ReturnDetail decide(UUID actorId, UUID returnId, DecisionRequest request) {
        return repository.decide(actorId, returnId, request);
    }

    @Override
    public ReturnDetail processRefund(UUID actorId, UUID returnId) {
        return repository.processRefund(actorId, returnId);
    }

    @Override
    public boolean applyPaymentRefundCompleted(UUID refundId) {
        return repository.applyPaymentRefundCompleted(refundId);
    }
}
