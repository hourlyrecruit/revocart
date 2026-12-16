package com.revocart.supportnotification.service.impl;

import com.revocart.supportnotification.dto.request.AdminRecipientRequest;
import com.revocart.supportnotification.dto.request.DispatchRequest;
import com.revocart.supportnotification.dto.request.PreferenceRequest;
import com.revocart.supportnotification.dto.request.TemplateRequest;
import com.revocart.supportnotification.dto.response.AdminRecipientResponse;
import com.revocart.supportnotification.dto.response.DeliveryResponse;
import com.revocart.supportnotification.dto.response.PageResponse;
import com.revocart.supportnotification.dto.response.PreferenceResponse;
import com.revocart.supportnotification.dto.response.TemplateResponse;
import com.revocart.supportnotification.repository.NotificationDeliveryRepository;
import com.revocart.supportnotification.service.NotificationDeliveryService;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class NotificationDeliveryServiceImpl implements NotificationDeliveryService {

    private final NotificationDeliveryRepository repository;

    public NotificationDeliveryServiceImpl(NotificationDeliveryRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<DeliveryResponse> dispatch(DispatchRequest request) {
        return repository.dispatch(request);
    }

    @Override
    public void dispatchAdminOperational(String eventCategory, String notificationType, String title, String message,
                                         String relatedEntityType, UUID relatedEntityId, String dedupeKey) {
        repository.dispatchAdminOperational(eventCategory, notificationType, title, message, relatedEntityType, relatedEntityId, dedupeKey);
    }

    @Override
    public DeliveryResponse manualRetry(UUID actorId, UUID deliveryId) {
        return repository.manualRetry(actorId, deliveryId);
    }

    @Override
    public void retryDueDeliveries() {
        repository.retryDueDeliveries();
    }

    @Override
    public TemplateResponse createTemplate(UUID actorId, TemplateRequest request) {
        return repository.createTemplate(actorId, request);
    }

    @Override
    public TemplateResponse updateTemplate(UUID actorId, UUID templateId, TemplateRequest request) {
        return repository.updateTemplate(actorId, templateId, request);
    }

    @Override
    public TemplateResponse setTemplateActive(UUID actorId, UUID templateId, boolean active, String note) {
        return repository.setTemplateActive(actorId, templateId, active, note);
    }

    @Override
    public List<TemplateResponse> listTemplates() {
        return repository.listTemplates();
    }

    @Override
    public TemplateResponse getTemplate(UUID id) {
        return repository.getTemplate(id);
    }

    @Override
    public List<Map<String, Object>> listTemplateVersions(UUID templateId) {
        return repository.listTemplateVersions(templateId);
    }

    @Override
    public List<Map<String, Object>> listTemplateAudit(UUID templateId) {
        return repository.listTemplateAudit(templateId);
    }

    @Override
    public PreferenceResponse savePreference(UUID principalId, String principalType, PreferenceRequest request) {
        return repository.savePreference(principalId, principalType, request);
    }

    @Override
    public List<PreferenceResponse> listPreferences(UUID principalId, String principalType) {
        return repository.listPreferences(principalId, principalType);
    }

    @Override
    public AdminRecipientResponse saveAdminRecipient(UUID adminId, UUID actorId, AdminRecipientRequest request) {
        return repository.saveAdminRecipient(adminId, actorId, request);
    }

    @Override
    public List<AdminRecipientResponse> listAdminRecipients(UUID adminId) {
        return repository.listAdminRecipients(adminId);
    }

    @Override
    public PageResponse<DeliveryResponse> listDeliveries(String status, String channel, String category,
                                                          UUID userId, int page, int size) {
        return repository.listDeliveries(status, channel, category, userId, page, size);
    }

    @Override
    public DeliveryResponse getDelivery(UUID id) {
        return repository.getDelivery(id);
    }
}
