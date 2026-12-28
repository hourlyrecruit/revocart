package com.revocart.operations.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Supplier details.")
public record SupplierResponse(
        @Schema(description = "Supplier ID.") UUID id,
        @Schema(description = "Supplier code.") String supplierCode,
        @Schema(description = "Supplier name.") String name,
        @Schema(description = "Contact person.") String contactPerson,
        @Schema(description = "Email address.") String email,
        @Schema(description = "Phone number.") String phone,
        @Schema(description = "Address.") String address,
        @Schema(description = "GST identification number.") String gstin,
        @Schema(description = "Payment terms.") String paymentTerms,
        @Schema(description = "True when the supplier is active.") boolean active,
        @Schema(description = "Optional notes.") String notes,
        @Schema(description = "Creation time.") Instant createdAt,
        @Schema(description = "Last update time.") Instant updatedAt) {
}
