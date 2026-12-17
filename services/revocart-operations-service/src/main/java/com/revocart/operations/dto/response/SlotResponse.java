package com.revocart.operations.dto.response;

public record SlotResponse(java.time.Instant start, java.time.Instant end, boolean available, int remaining) {
    }
