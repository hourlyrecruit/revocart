package com.revocart.operations.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to create or update a supplier.")
public record SupplierRequest(
        @Schema(description = "Supplier code.") String supplierCode,
        @Schema(description = "Supplier name.") String name,
        @Schema(description = "Contact person.") String contactPerson,
        @Schema(description = "Email address.") String email,
        @Schema(description = "Phone number.") String phone,
        @Schema(description = "Address.") String address,
        @Schema(description = "GST identification number.") String gstin,
        @Schema(description = "Payment terms.") String paymentTerms,
        @Schema(description = "Optional notes.") String notes) {
}
