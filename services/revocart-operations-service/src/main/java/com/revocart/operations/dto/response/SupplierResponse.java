package com.revocart.operations.dto.response;

import java.time.Instant;
import java.util.UUID;

public record SupplierResponse(UUID id, String supplierCode, String name, String contactPerson,
                                   String email, String phone, String address, String gstin,
                                   String paymentTerms, boolean active, String notes, Instant createdAt,
                                   Instant updatedAt) {
    }
