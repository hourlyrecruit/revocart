package com.revocart.pricingcheckout.dto.request;

public record GstRegistrationRequest(String legalBusinessName, String businessAddress, String gstin,
                                     String state, String stateCode, String invoiceSeriesPrefix) {
}
