package com.revocart.operations.dto.request;

public record SupplierRequest(String supplierCode, String name, String contactPerson, String email,
                                  String phone, String address, String gstin, String paymentTerms, String notes) {
    }
