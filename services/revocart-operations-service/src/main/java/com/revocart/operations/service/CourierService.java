package com.revocart.operations.service;

import com.revocart.operations.dto.request.CourierProviderRequest;
import com.revocart.operations.dto.request.CourierRegionRequest;
import com.revocart.operations.dto.request.CourierSelectionRequest;
import com.revocart.operations.dto.request.TrackingUpdateRequest;
import com.revocart.operations.dto.response.CourierProviderResponse;
import com.revocart.operations.dto.response.CourierRegionResponse;
import com.revocart.operations.dto.response.CourierSelectionResponse;
import com.revocart.operations.dto.response.TrackingEventResponse;
import com.revocart.operations.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public interface CourierService {

    public CourierProviderResponse createProvider(UUID actorId, CourierProviderRequest request);

    public CourierProviderResponse updateProvider(UUID actorId, UUID providerId, CourierProviderRequest request);

    public CourierProviderResponse setProviderActive(UUID actorId, UUID providerId, boolean active);

    public List<CourierProviderResponse> listProviders();

    public CourierProviderResponse getProvider(UUID id);

    public CourierProviderResponse getProviderByCode(String code);

    public CourierRegionResponse addRegion(UUID providerId, CourierRegionRequest request);

    public List<CourierRegionResponse> listRegions(UUID providerId);

    public CourierRegionResponse getRegion(UUID id);

    public CourierRegionResponse setRegionActive(UUID actorId, UUID regionId, boolean active);

    public CourierSelectionResponse selectCourier(CourierSelectionRequest request);

    public TrackingEventResponse recordTracking(UUID actorId, TrackingUpdateRequest request, String source);

    public List<TrackingEventResponse> listTracking(UUID shipmentId);

}
