package com.revocart.supportnotification.dto.request;

public record TemplateRequest(String templateKey, String name, String channel, String eventCategory,
                              String subjectTemplate, String bodyTemplate, Boolean critical,
                              Boolean active, String changeNote) {
}
