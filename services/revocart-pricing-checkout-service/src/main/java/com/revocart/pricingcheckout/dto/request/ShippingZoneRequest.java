package com.revocart.pricingcheckout.dto.request;

public record ShippingZoneRequest(String name, String country, String state, String city, String pincodePrefix) {
}
