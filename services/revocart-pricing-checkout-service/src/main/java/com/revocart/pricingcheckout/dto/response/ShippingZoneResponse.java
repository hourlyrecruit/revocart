package com.revocart.pricingcheckout.dto.response;

import java.util.UUID;

public record ShippingZoneResponse(UUID id, String name, String country, String state, String city,
                                   String pincodePrefix, boolean active) {
}
