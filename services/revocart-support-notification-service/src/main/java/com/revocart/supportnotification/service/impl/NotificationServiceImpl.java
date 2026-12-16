package com.revocart.supportnotification.service.impl;

import com.revocart.supportnotification.dto.request.CreateNotificationRequest;
import com.revocart.supportnotification.dto.response.NotificationResponse;
import com.revocart.supportnotification.repository.NotificationRepository;
import com.revocart.supportnotification.service.NotificationService;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.UUID;

@Service
public class NotificationServiceImpl implements NotificationService {

    private final NotificationRepository repository;

    public NotificationServiceImpl(NotificationRepository repository) {
        this.repository = repository;
    }

    @Override
    public NotificationResponse createInternal(CreateNotificationRequest request) {
        return repository.createInternal(request);
    }

    @Override
    public NotificationResponse createInternalExtended(CreateNotificationRequest request, String category,
                                                      boolean critical, Map<String, Object> variables,
                                                      String recipientEmail, String recipientMobile,
                                                      String dedupeKey) {
        return repository.createInternalExtended(request, category, critical, variables, recipientEmail, recipientMobile, dedupeKey);
    }

    @Override
    public Map<String, Object> stats() {
        return repository.stats();
    }

    @Override
    public void notifyBuyer(UUID userId, String category, String type, String title, String message,
                            String relatedEntityType, UUID relatedEntityId, boolean critical,
                            String recipientEmail, String recipientMobile, String dedupeKey) {
        repository.notifyBuyer(userId, category, type, title, message, relatedEntityType, relatedEntityId, critical, recipientEmail, recipientMobile, dedupeKey);
    }
}
