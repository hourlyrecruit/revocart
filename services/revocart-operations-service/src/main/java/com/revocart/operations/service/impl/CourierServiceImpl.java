package com.revocart.operations.service.impl;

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

import com.revocart.operations.repository.CourierRepository;
import com.revocart.operations.service.CourierService;
import org.springframework.stereotype.Service;

@Service
public class CourierServiceImpl implements CourierService {

    private final CourierRepository repository;

    public CourierServiceImpl(CourierRepository repository) {
        this.repository = repository;
    }

    @Override
    public CourierProviderResponse createProvider(UUID actorId, CourierProviderRequest request) {
            return repository.createProvider(actorId, request);
        }

    @Override
    public CourierProviderResponse updateProvider(UUID actorId, UUID providerId, CourierProviderRequest request) {
            return repository.updateProvider(actorId, providerId, request);
        }

    @Override
    public CourierProviderResponse setProviderActive(UUID actorId, UUID providerId, boolean active) {
            return repository.setProviderActive(actorId, providerId, active);
        }

    @Override
    public List<CourierProviderResponse> listProviders() {
            return repository.listProviders();
        }

    @Override
    public CourierProviderResponse getProvider(UUID id) {
            return repository.getProvider(id);
        }

    @Override
    public CourierProviderResponse getProviderByCode(String code) {
            return repository.getProviderByCode(code);
        }

    @Override
    public CourierRegionResponse addRegion(UUID providerId, CourierRegionRequest request) {
            return repository.addRegion(providerId, request);
        }

    @Override
    public List<CourierRegionResponse> listRegions(UUID providerId) {
            return repository.listRegions(providerId);
        }

    @Override
    public CourierRegionResponse getRegion(UUID id) {
            return repository.getRegion(id);
        }

    @Override
    public CourierRegionResponse setRegionActive(UUID actorId, UUID regionId, boolean active) {
            return repository.setRegionActive(actorId, regionId, active);
        }

    @Override
    public CourierSelectionResponse selectCourier(CourierSelectionRequest request) {
            return repository.selectCourier(request);
        }

    @Override
    public TrackingEventResponse recordTracking(UUID actorId, TrackingUpdateRequest request, String source) {
            return repository.recordTracking(actorId, request, source);
        }

    @Override
    public List<TrackingEventResponse> listTracking(UUID shipmentId) {
            return repository.listTracking(shipmentId);
        }

}
