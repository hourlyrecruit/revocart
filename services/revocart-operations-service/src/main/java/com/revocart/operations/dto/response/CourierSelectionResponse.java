package com.revocart.operations.dto.response;

import com.revocart.operations.dto.response.CourierProviderResponse;
import com.revocart.operations.dto.response.CourierRegionResponse;
import java.math.BigDecimal;
import java.util.List;

public record CourierSelectionResponse(CourierProviderResponse provider, CourierRegionResponse region,
                                           BigDecimal cost, Integer etaMinDays, Integer etaMaxDays,
                                           String rule, List<String> evaluatedProviderCodes) {
    }
