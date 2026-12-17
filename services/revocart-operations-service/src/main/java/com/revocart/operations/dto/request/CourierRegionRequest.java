package com.revocart.operations.dto.request;

import java.math.BigDecimal;

public record CourierRegionRequest(String state, String city, String pincodePrefix, BigDecimal baseCost,
                                       Integer etaMinDays, Integer etaMaxDays) {
    }
