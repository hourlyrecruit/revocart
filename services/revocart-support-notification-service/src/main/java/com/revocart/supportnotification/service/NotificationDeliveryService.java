package com.revocart.supportnotification.service;

import com.revocart.supportnotification.dto.request.AdminRecipientRequest;
import com.revocart.supportnotification.dto.request.DispatchRequest;
import com.revocart.supportnotification.dto.request.PreferenceRequest;
import com.revocart.supportnotification.dto.request.TemplateRequest;
import com.revocart.supportnotification.dto.response.AdminRecipientResponse;
import com.revocart.supportnotification.dto.response.DeliveryResponse;
import com.revocart.supportnotification.dto.response.PageResponse;
import com.revocart.supportnotification.dto.response.PreferenceResponse;
import com.revocart.supportnotification.dto.response.TemplateResponse;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface NotificationDeliveryService {

    List<DeliveryResponse> dispatch(DispatchRequest request);

    void dispatchAdminOperational(String eventCategory, String notificationType, String title, String message,
                                 String relatedEntityType, UUID relatedEntityId, String dedupeKey);

    DeliveryResponse manualRetry(UUID actorId, UUID deliveryId);

    void retryDueDeliveries();

    TemplateResponse createTemplate(UUID actorId, TemplateRequest request);

    TemplateResponse updateTemplate(UUID actorId, UUID templateId, TemplateRequest request);

    TemplateResponse setTemplateActive(UUID actorId, UUID templateId, boolean active, String note);

    List<TemplateResponse> listTemplates();

    TemplateResponse getTemplate(UUID id);

    List<Map<String, Object>> listTemplateVersions(UUID templateId);

    List<Map<String, Object>> listTemplateAudit(UUID templateId);

    PreferenceResponse savePreference(UUID principalId, String principalType, PreferenceRequest request);

    List<PreferenceResponse> listPreferences(UUID principalId, String principalType);

    AdminRecipientResponse saveAdminRecipient(UUID adminId, UUID actorId, AdminRecipientRequest request);

    List<AdminRecipientResponse> listAdminRecipients(UUID adminId);

    PageResponse<DeliveryResponse> listDeliveries(String status, String channel, String category,
                                                  UUID userId, int page, int size);

    DeliveryResponse getDelivery(UUID id);
}
