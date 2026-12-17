package com.revocart.operations.dto.request;

public record SectionRequest(String sectionKey, String title, String sectionType, Integer displayOrder,
                                 String startsAt, String endsAt) {
    }
