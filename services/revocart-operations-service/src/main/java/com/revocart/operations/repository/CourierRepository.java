package com.revocart.operations.repository;

import com.revocart.operations.dto.request.CourierProviderRequest;
import com.revocart.operations.dto.request.CourierRegionRequest;
import com.revocart.operations.dto.request.CourierSelectionRequest;
import com.revocart.operations.dto.request.TrackingUpdateRequest;
import com.revocart.operations.dto.response.CourierProviderResponse;
import com.revocart.operations.dto.response.CourierRegionResponse;
import com.revocart.operations.dto.response.CourierSelectionResponse;
import com.revocart.operations.dto.response.TrackingEventResponse;
import com.revocart.operations.exception.ApiException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.Tuple;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class CourierRepository {

    private static final Set<String> SOURCES = Set.of("MANUAL", "AUTO", "WEBHOOK");
    private static final Set<String> TRACKING_STATUSES = Set.of("PICKED_UP", "IN_TRANSIT", "OUT_FOR_DELIVERY",
            "DELIVERED", "DELIVERY_FAILED", "RETURNED", "EXCEPTION", "UNKNOWN");

    private final EntityManager em;
    private final CourierProviderJpaRepository providerRepository;

    public CourierRepository(EntityManager em, CourierProviderJpaRepository providerRepository) {
        this.em = em;
        this.providerRepository = providerRepository;
    }

    @Transactional
    public CourierProviderResponse createProvider(UUID actorId, CourierProviderRequest request) {
        validateProvider(request);
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        if (providerRepository.existsByCode(code)) {
            throw new ApiException(HttpStatus.CONFLICT, "COURIER_CODE_EXISTS", "Courier provider code already exists.");
        }
        UUID id = UUID.randomUUID();
        em.createNativeQuery("""
                INSERT INTO courier_providers (id, code, name, tracking_url_template, api_base_url, api_key_config_ref,
                    manual_selection_allowed, automatic_selection, active, created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, TRUE, ?, NOW(), NOW())
                """)
                .setParameter(1, id).setParameter(2, code).setParameter(3, request.name().trim())
                .setParameter(4, blankToNull(request.trackingUrlTemplate()))
                .setParameter(5, blankToNull(request.apiBaseUrl()))
                .setParameter(6, blankToNull(request.apiKeyConfigRef()))
                .setParameter(7, request.manualSelectionAllowed() == null || request.manualSelectionAllowed())
                .setParameter(8, request.automaticSelection() != null && request.automaticSelection())
                .setParameter(9, actorId).executeUpdate();
        return getProvider(id);
    }

    @Transactional
    public CourierProviderResponse updateProvider(UUID actorId, UUID providerId, CourierProviderRequest request) {
        getProvider(providerId);
        validateProvider(request);
        em.createNativeQuery("""
                UPDATE courier_providers SET name = ?, tracking_url_template = ?, api_base_url = ?,
                    api_key_config_ref = ?, manual_selection_allowed = ?, automatic_selection = ?, updated_at = NOW()
                WHERE id = ?
                """)
                .setParameter(1, request.name().trim())
                .setParameter(2, blankToNull(request.trackingUrlTemplate()))
                .setParameter(3, blankToNull(request.apiBaseUrl()))
                .setParameter(4, blankToNull(request.apiKeyConfigRef()))
                .setParameter(5, request.manualSelectionAllowed() == null || request.manualSelectionAllowed())
                .setParameter(6, request.automaticSelection() != null && request.automaticSelection())
                .setParameter(7, providerId).executeUpdate();
        return getProvider(providerId);
    }

    @Transactional
    public CourierProviderResponse setProviderActive(UUID actorId, UUID providerId, boolean active) {
        getProvider(providerId);
        em.createNativeQuery("UPDATE courier_providers SET active = ?, updated_at = NOW() WHERE id = ?")
                .setParameter(1, active).setParameter(2, providerId).executeUpdate();
        return getProvider(providerId);
    }

    @Transactional(readOnly = true)
    public List<CourierProviderResponse> listProviders() {
        List<Tuple> rows = queryTuples("SELECT * FROM courier_providers ORDER BY name");
        List<CourierProviderResponse> result = new ArrayList<>();
        for (Tuple t : rows) result.add(mapProvider(t));
        return result;
    }

    @Transactional(readOnly = true)
    public CourierProviderResponse getProvider(UUID id) {
        List<Tuple> rows = queryTuples("SELECT * FROM courier_providers WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "COURIER_PROVIDER_NOT_FOUND", "Courier provider was not found.");
        }
        return mapProvider(rows.get(0));
    }

    @Transactional(readOnly = true)
    public CourierProviderResponse getProviderByCode(String code) {
        List<Tuple> rows = queryTuples("SELECT * FROM courier_providers WHERE UPPER(code) = ?",
                code.trim().toUpperCase(Locale.ROOT));
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "COURIER_PROVIDER_NOT_FOUND", "Courier provider was not found.");
        }
        return mapProvider(rows.get(0));
    }

    @Transactional
    public CourierRegionResponse addRegion(UUID providerId, CourierRegionRequest request) {
        getProvider(providerId);
        if (request == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Region request is required.");
        }
        if (request.baseCost() != null && request.baseCost().compareTo(java.math.BigDecimal.ZERO) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Base cost cannot be negative.");
        }
        int minDays = request.etaMinDays() == null ? 1 : request.etaMinDays();
        int maxDays = request.etaMaxDays() == null ? Math.max(1, minDays) : request.etaMaxDays();
        if (minDays < 0 || maxDays < minDays) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Invalid ETA range.");
        }
        UUID id = UUID.randomUUID();
        em.createNativeQuery("""
                INSERT INTO courier_service_regions (id, courier_id, state, city, pincode_prefix, base_cost,
                    eta_min_days, eta_max_days, active, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, TRUE, NOW())
                """)
                .setParameter(1, id).setParameter(2, providerId)
                .setParameter(3, blankToNull(request.state())).setParameter(4, blankToNull(request.city()))
                .setParameter(5, blankToNull(request.pincodePrefix()))
                .setParameter(6, request.baseCost() == null ? java.math.BigDecimal.ZERO : request.baseCost())
                .setParameter(7, minDays).setParameter(8, maxDays).executeUpdate();
        return getRegion(id);
    }

    @Transactional(readOnly = true)
    public List<CourierRegionResponse> listRegions(UUID providerId) {
        List<Tuple> rows;
        if (providerId != null) {
            rows = queryTuples("SELECT * FROM courier_service_regions WHERE courier_id = ? ORDER BY state, city", providerId);
        } else {
            rows = queryTuples("SELECT * FROM courier_service_regions ORDER BY courier_id, state, city");
        }
        List<CourierRegionResponse> result = new ArrayList<>();
        for (Tuple t : rows) result.add(mapRegion(t));
        return result;
    }

    @Transactional(readOnly = true)
    public CourierRegionResponse getRegion(UUID id) {
        List<Tuple> rows = queryTuples("SELECT * FROM courier_service_regions WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "COURIER_REGION_NOT_FOUND", "Courier service region was not found.");
        }
        return mapRegion(rows.get(0));
    }

    @Transactional
    public CourierRegionResponse setRegionActive(UUID actorId, UUID regionId, boolean active) {
        getRegion(regionId);
        em.createNativeQuery("UPDATE courier_service_regions SET active = ? WHERE id = ?")
                .setParameter(1, active).setParameter(2, regionId).executeUpdate();
        return getRegion(regionId);
    }

    @Transactional(readOnly = true)
    public CourierSelectionResponse selectCourier(CourierSelectionRequest request) {
        if (request == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Selection request is required.");
        }
        if (!isBlank(request.overrideProviderCode())) {
            CourierProviderResponse override = getProviderByCode(request.overrideProviderCode());
            if (!override.active()) {
                throw new ApiException(HttpStatus.CONFLICT, "COURIER_PROVIDER_INACTIVE",
                        "Override courier provider is not active.");
            }
            CourierRegionResponse region = bestRegion(override.id(), request);
            return new CourierSelectionResponse(override, region, region == null ? java.math.BigDecimal.ZERO : region.baseCost(),
                    region == null ? null : region.etaMinDays(), region == null ? null : region.etaMaxDays(),
                    "ADMIN_OVERRIDE", List.of(override.code()));
        }
        List<CourierProviderResponse> providers = listProviders().stream()
                .filter(CourierProviderResponse::active)
                .filter(p -> request.includeManual() == null || request.includeManual() || p.automaticSelection())
                .toList();
        List<Candidate> candidates = new ArrayList<>();
        for (CourierProviderResponse provider : providers) {
            CourierRegionResponse region = bestRegion(provider.id(), request);
            if (region == null) {
                continue;
            }
            boolean preferred = !isBlank(request.preferredProviderCode())
                    && provider.code().equalsIgnoreCase(request.preferredProviderCode().trim());
            candidates.add(new Candidate(provider, region, preferred));
        }
        if (candidates.isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "NO_COURIER_AVAILABLE",
                    "No courier provider serves the supplied destination.");
        }
        candidates.sort(Comparator
                .comparing((Candidate c) -> !c.preferred())
                .thenComparing(c -> c.region().baseCost())
                .thenComparing(c -> c.region().etaMinDays())
                .thenComparing(c -> c.provider().code()));
        Candidate best = candidates.get(0);
        String rule = best.preferred() ? "PREFERRED_PROVIDER" : "REGION_COST_ETA";
        return new CourierSelectionResponse(best.provider(), best.region(), best.region().baseCost(),
                best.region().etaMinDays(), best.region().etaMaxDays(), rule,
                candidates.stream().map(c -> c.provider().code()).toList());
    }

    @Transactional
    public TrackingEventResponse recordTracking(UUID actorId, TrackingUpdateRequest request, String source) {
        if (request == null || request.shipmentId() == null || isBlank(request.courierCode())
                || isBlank(request.status())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Shipment, courier code and tracking status are required.");
        }
        CourierProviderResponse provider = getProviderByCode(request.courierCode());
        String status = request.status().trim().toUpperCase(Locale.ROOT);
        if (!TRACKING_STATUSES.contains(status)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_TRACKING_STATUS", "Unsupported tracking status.");
        }
        String normalizedSource = source == null ? "MANUAL" : source.trim().toUpperCase(Locale.ROOT);
        if (!SOURCES.contains(normalizedSource)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_TRACKING_SOURCE", "Unsupported tracking source.");
        }
        Instant eventTime = request.eventTime() == null ? Instant.now() : request.eventTime().toInstant();
        UUID id = UUID.randomUUID();
        em.createNativeQuery("""
                INSERT INTO courier_tracking_events (id, shipment_id, courier_code, tracking_number, status, location,
                    remarks, source, event_time, recorded_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW())
                """)
                .setParameter(1, id).setParameter(2, request.shipmentId()).setParameter(3, provider.code())
                .setParameter(4, blankToNull(request.trackingNumber())).setParameter(5, status)
                .setParameter(6, blankToNull(request.location())).setParameter(7, blankToNull(request.remarks()))
                .setParameter(8, normalizedSource).setParameter(9, Timestamp.from(eventTime))
                .setParameter(10, actorId).executeUpdate();
        String trackingUrl = buildTrackingUrl(provider.trackingUrlTemplate(),
                isBlank(request.trackingNumber()) ? null : request.trackingNumber().trim());
        return new TrackingEventResponse(id, request.shipmentId(), provider.code(), request.trackingNumber(),
                status, request.location(), request.remarks(), normalizedSource, eventTime, actorId, trackingUrl);
    }

    @Transactional(readOnly = true)
    public List<TrackingEventResponse> listTracking(UUID shipmentId) {
        List<Tuple> rows = queryTuples("""
                SELECT e.* FROM courier_tracking_events e WHERE e.shipment_id = ? ORDER BY e.event_time DESC, e.created_at DESC
                """, shipmentId);
        List<TrackingEventResponse> result = new ArrayList<>();
        for (Tuple t : rows) {
            CourierProviderResponse provider = null;
            try {
                provider = getProviderByCode(t.get("courier_code", String.class));
            } catch (ApiException ignored) {
            }
            result.add(new TrackingEventResponse(
                    t.get("id", UUID.class), t.get("shipment_id", UUID.class),
                    t.get("courier_code", String.class), t.get("tracking_number", String.class),
                    t.get("status", String.class), t.get("location", String.class),
                    t.get("remarks", String.class), t.get("source", String.class),
                    toInstant(t.get("event_time")), t.get("recorded_by", UUID.class),
                    provider == null ? null : buildTrackingUrl(provider.trackingUrlTemplate(),
                            t.get("tracking_number", String.class))));
        }
        return result;
    }

    private CourierRegionResponse bestRegion(UUID providerId, CourierSelectionRequest request) {
        List<Tuple> rows = queryTuples("""
                SELECT * FROM courier_service_regions WHERE courier_id = ? AND active = TRUE
                ORDER BY base_cost, eta_min_days
                """, providerId);
        List<CourierRegionResponse> regions = new ArrayList<>();
        for (Tuple t : rows) regions.add(mapRegion(t));
        for (CourierRegionResponse region : regions) {
            boolean matches = true;
            if (region.state() != null) {
                matches = !isBlank(request.state()) && region.state().equalsIgnoreCase(request.state().trim());
            }
            if (matches && region.city() != null) {
                matches = !isBlank(request.city()) && region.city().equalsIgnoreCase(request.city().trim());
            }
            if (matches && region.pincodePrefix() != null) {
                matches = !isBlank(request.pincode()) && request.pincode().trim().startsWith(region.pincodePrefix());
            }
            if (matches) {
                return region;
            }
        }
        return null;
    }

    private String buildTrackingUrl(String template, String trackingNumber) {
        if (isBlank(template) || isBlank(trackingNumber)) {
            return null;
        }
        return template.replace("{trackingNumber}", trackingNumber.trim());
    }

    private void validateProvider(CourierProviderRequest request) {
        if (request == null || isBlank(request.code()) || isBlank(request.name())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Courier code and name are required.");
        }
    }

    private CourierProviderResponse mapProvider(Tuple t) {
        return new CourierProviderResponse(t.get("id", UUID.class), t.get("code", String.class),
                t.get("name", String.class), t.get("tracking_url_template", String.class),
                t.get("api_base_url", String.class), t.get("api_key_config_ref", String.class),
                Boolean.TRUE.equals(t.get("manual_selection_allowed")),
                Boolean.TRUE.equals(t.get("automatic_selection")), Boolean.TRUE.equals(t.get("active")),
                t.get("created_by", UUID.class), toInstant(t.get("created_at")), toInstant(t.get("updated_at")));
    }

    private CourierRegionResponse mapRegion(Tuple t) {
        return new CourierRegionResponse(t.get("id", UUID.class), t.get("courier_id", UUID.class),
                t.get("state", String.class), t.get("city", String.class),
                t.get("pincode_prefix", String.class), t.get("base_cost", java.math.BigDecimal.class),
                ((Number) t.get("eta_min_days")).intValue(), ((Number) t.get("eta_max_days")).intValue(),
                Boolean.TRUE.equals(t.get("active")));
    }

    private Instant toInstant(Object value) {
        if (value == null) return null;
        if (value instanceof Instant i) return i;
        if (value instanceof Timestamp ts) return ts.toInstant();
        if (value instanceof java.time.OffsetDateTime odt) return odt.toInstant();
        return null;
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    @SuppressWarnings("unchecked")
    private List<Tuple> queryTuples(String sql, Object... params) {
        Query q = em.createNativeQuery(sql, Tuple.class);
        for (int i = 0; i < params.length; i++) q.setParameter(i + 1, params[i]);
        return q.getResultList();
    }

    private record Candidate(CourierProviderResponse provider, CourierRegionResponse region, boolean preferred) {
    }
}
