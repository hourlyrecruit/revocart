package com.revocart.supportnotification.service;

import com.revocart.supportnotification.dto.request.CreateNotificationRequest;
import com.revocart.supportnotification.dto.response.NotificationResponse;

import java.util.Map;
import java.util.UUID;

public interface NotificationService {

    NotificationResponse createInternal(CreateNotificationRequest request);

    NotificationResponse createInternalExtended(CreateNotificationRequest request, String category,
                                                boolean critical, Map<String, Object> variables,
                                                String recipientEmail, String recipientMobile,
                                                String dedupeKey);

    Map<String, Object> stats();

    void notifyBuyer(UUID userId, String category, String type, String title, String message,
                      String relatedEntityType, UUID relatedEntityId, boolean critical,
                      String recipientEmail, String recipientMobile, String dedupeKey);
}
