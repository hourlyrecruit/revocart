package com.revocart.operations.dto.response;

import java.math.BigDecimal;
import java.util.UUID;

public record CourierRegionResponse(UUID id, UUID courierId, String state, String city, String pincodePrefix,
                                        BigDecimal baseCost, int etaMinDays, int etaMaxDays, boolean active) {
    }
