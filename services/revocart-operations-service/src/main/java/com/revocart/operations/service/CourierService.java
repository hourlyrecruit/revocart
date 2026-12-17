package com.revocart.operations.service;

import com.revocart.operations.dto.request.CourierProviderRequest;
import com.revocart.operations.dto.request.CourierRegionRequest;
import com.revocart.operations.dto.request.CourierSelectionRequest;
import com.revocart.operations.dto.request.TrackingUpdateRequest;
import com.revocart.operations.dto.response.CourierProviderResponse;
import com.revocart.operations.dto.response.CourierRegionResponse;
import com.revocart.operations.dto.response.CourierSelectionResponse;
import com.revocart.operations.dto.response.TrackingEventResponse;
import java.util.List;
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
