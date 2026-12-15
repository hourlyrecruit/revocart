package com.revocart.orderfulfillment.dto.request;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AddressSnapshotRequest(
    @NotBlank @Size(max=200) String fullName,
    @NotBlank @Size(max=500) String line1,
    @Size(max=500) String line2,
    @NotBlank @Size(max=100) String city,
    @NotBlank @Size(max=100) String state,
    @NotBlank @Size(max=12) String postalCode,
    @NotBlank @Size(max=100) String country,
    @Size(max=20) String phone
) {}
