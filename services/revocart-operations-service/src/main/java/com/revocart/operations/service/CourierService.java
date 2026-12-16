package com.revocart.operations.service;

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

@Service
public class CourierService {

    private static final Set<String> SOURCES = Set.of("MANUAL", "AUTO", "WEBHOOK");
    private static final Set<String> TRACKING_STATUSES = Set.of("PICKED_UP", "IN_TRANSIT", "OUT_FOR_DELIVERY",
            "DELIVERED", "DELIVERY_FAILED", "RETURNED", "EXCEPTION", "UNKNOWN");

    private final JdbcTemplate jdbc;

    public CourierService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public CourierProviderResponse createProvider(UUID actorId, CourierProviderRequest request) {
        validateProvider(request);
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        Long exists = jdbc.queryForObject("SELECT COUNT(*) FROM courier_providers WHERE code = ?", Long.class, code);
        if (exists != null && exists > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "COURIER_CODE_EXISTS", "Courier provider code already exists.");
        }
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO courier_providers (id, code, name, tracking_url_template, api_base_url, api_key_config_ref,
                    manual_selection_allowed, automatic_selection, active, created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, TRUE, ?, NOW(), NOW())
                """, id, code, request.name().trim(), blankToNull(request.trackingUrlTemplate()),
                blankToNull(request.apiBaseUrl()), blankToNull(request.apiKeyConfigRef()),
                request.manualSelectionAllowed() == null || request.manualSelectionAllowed(),
                request.automaticSelection() != null && request.automaticSelection(), actorId);
        return getProvider(id);
    }

    @Transactional
    public CourierProviderResponse updateProvider(UUID actorId, UUID providerId, CourierProviderRequest request) {
        getProvider(providerId);
        validateProvider(request);
        jdbc.update("""
                UPDATE courier_providers SET name = ?, tracking_url_template = ?, api_base_url = ?,
                    api_key_config_ref = ?, manual_selection_allowed = ?, automatic_selection = ?, updated_at = NOW()
                WHERE id = ?
                """, request.name().trim(), blankToNull(request.trackingUrlTemplate()),
                blankToNull(request.apiBaseUrl()), blankToNull(request.apiKeyConfigRef()),
                request.manualSelectionAllowed() == null || request.manualSelectionAllowed(),
                request.automaticSelection() != null && request.automaticSelection(), providerId);
        return getProvider(providerId);
    }

    @Transactional
    public CourierProviderResponse setProviderActive(UUID actorId, UUID providerId, boolean active) {
        getProvider(providerId);
        jdbc.update("UPDATE courier_providers SET active = ?, updated_at = NOW() WHERE id = ?", active, providerId);
        return getProvider(providerId);
    }

    @Transactional(readOnly = true)
    public List<CourierProviderResponse> listProviders() {
        return jdbc.query("SELECT * FROM courier_providers ORDER BY name", (rs, n) -> mapProvider(rs));
    }

    @Transactional(readOnly = true)
    public CourierProviderResponse getProvider(UUID id) {
        List<CourierProviderResponse> rows = jdbc.query("SELECT * FROM courier_providers WHERE id = ?",
                (rs, n) -> mapProvider(rs), id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "COURIER_PROVIDER_NOT_FOUND", "Courier provider was not found.");
        }
        return rows.get(0);
    }

    @Transactional(readOnly = true)
    public CourierProviderResponse getProviderByCode(String code) {
        List<CourierProviderResponse> rows = jdbc.query("SELECT * FROM courier_providers WHERE UPPER(code) = ?",
                (rs, n) -> mapProvider(rs), code.trim().toUpperCase(Locale.ROOT));
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "COURIER_PROVIDER_NOT_FOUND", "Courier provider was not found.");
        }
        return rows.get(0);
    }

    @Transactional
    public CourierRegionResponse addRegion(UUID providerId, CourierRegionRequest request) {
        getProvider(providerId);
        if (request == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Region request is required.");
        }
        if (request.baseCost() != null && request.baseCost().compareTo(BigDecimal.ZERO) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Base cost cannot be negative.");
        }
        int minDays = request.etaMinDays() == null ? 1 : request.etaMinDays();
        int maxDays = request.etaMaxDays() == null ? Math.max(1, minDays) : request.etaMaxDays();
        if (minDays < 0 || maxDays < minDays) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Invalid ETA range.");
        }
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO courier_service_regions (id, courier_id, state, city, pincode_prefix, base_cost,
                    eta_min_days, eta_max_days, active, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, TRUE, NOW())
                """, id, providerId, blankToNull(request.state()), blankToNull(request.city()),
                blankToNull(request.pincodePrefix()),
                request.baseCost() == null ? BigDecimal.ZERO : request.baseCost(), minDays, maxDays);
        return getRegion(id);
    }

    @Transactional(readOnly = true)
    public List<CourierRegionResponse> listRegions(UUID providerId) {
        if (providerId != null) {
            return jdbc.query("SELECT * FROM courier_service_regions WHERE courier_id = ? ORDER BY state, city",
                    (rs, n) -> mapRegion(rs), providerId);
        }
        return jdbc.query("SELECT * FROM courier_service_regions ORDER BY courier_id, state, city",
                (rs, n) -> mapRegion(rs));
    }

    @Transactional(readOnly = true)
    public CourierRegionResponse getRegion(UUID id) {
        List<CourierRegionResponse> rows = jdbc.query("SELECT * FROM courier_service_regions WHERE id = ?",
                (rs, n) -> mapRegion(rs), id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "COURIER_REGION_NOT_FOUND", "Courier service region was not found.");
        }
        return rows.get(0);
    }

    @Transactional
    public CourierRegionResponse setRegionActive(UUID actorId, UUID regionId, boolean active) {
        getRegion(regionId);
        jdbc.update("UPDATE courier_service_regions SET active = ? WHERE id = ?", active, regionId);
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
            return new CourierSelectionResponse(override, region, region == null ? BigDecimal.ZERO : region.baseCost(),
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
        Instant eventTime = request.eventTime() == null ? Instant.now() : request.eventTime();
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO courier_tracking_events (id, shipment_id, courier_code, tracking_number, status, location,
                    remarks, source, event_time, recorded_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW())
                """, id, request.shipmentId(), provider.code(), blankToNull(request.trackingNumber()), status,
                blankToNull(request.location()), blankToNull(request.remarks()), normalizedSource,
                Timestamp.from(eventTime), actorId);
        String trackingUrl = buildTrackingUrl(provider.trackingUrlTemplate(),
                isBlank(request.trackingNumber()) ? null : request.trackingNumber().trim());
        return new TrackingEventResponse(id, request.shipmentId(), provider.code(), request.trackingNumber(),
                status, request.location(), request.remarks(), normalizedSource, eventTime, actorId, trackingUrl);
    }

    @Transactional(readOnly = true)
    public List<TrackingEventResponse> listTracking(UUID shipmentId) {
        return jdbc.query("""
                SELECT e.* FROM courier_tracking_events e WHERE e.shipment_id = ? ORDER BY e.event_time DESC, e.created_at DESC
                """, (rs, n) -> {
            CourierProviderResponse provider = null;
            try {
                provider = getProviderByCode(rs.getString("courier_code"));
            } catch (ApiException ignored) {
                // Provider may have been removed after historical events were recorded.
            }
            return new TrackingEventResponse(rs.getObject("id", UUID.class),
                    rs.getObject("shipment_id", UUID.class), rs.getString("courier_code"),
                    rs.getString("tracking_number"), rs.getString("status"), rs.getString("location"),
                    rs.getString("remarks"), rs.getString("source"),
                    toInstant(rs.getTimestamp("event_time")), rs.getObject("recorded_by", UUID.class),
                    provider == null ? null : buildTrackingUrl(provider.trackingUrlTemplate(),
                            rs.getString("tracking_number")));
        }, shipmentId);
    }

    private CourierRegionResponse bestRegion(UUID providerId, CourierSelectionRequest request) {
        List<CourierRegionResponse> regions = jdbc.query("""
                SELECT * FROM courier_service_regions WHERE courier_id = ? AND active = TRUE
                ORDER BY base_cost, eta_min_days
                """, (rs, n) -> mapRegion(rs), providerId);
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

    private CourierProviderResponse mapProvider(ResultSet rs) throws SQLException {
        return new CourierProviderResponse(rs.getObject("id", UUID.class), rs.getString("code"),
                rs.getString("name"), rs.getString("tracking_url_template"), rs.getString("api_base_url"),
                rs.getString("api_key_config_ref"), rs.getBoolean("manual_selection_allowed"),
                rs.getBoolean("automatic_selection"), rs.getBoolean("active"),
                rs.getObject("created_by", UUID.class), toInstant(rs.getTimestamp("created_at")),
                toInstant(rs.getTimestamp("updated_at")));
    }

    private CourierRegionResponse mapRegion(ResultSet rs) throws SQLException {
        return new CourierRegionResponse(rs.getObject("id", UUID.class), rs.getObject("courier_id", UUID.class),
                rs.getString("state"), rs.getString("city"), rs.getString("pincode_prefix"),
                rs.getBigDecimal("base_cost"), rs.getInt("eta_min_days"), rs.getInt("eta_max_days"),
                rs.getBoolean("active"));
    }

    private Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private record Candidate(CourierProviderResponse provider, CourierRegionResponse region, boolean preferred) {
    }

    public record CourierProviderRequest(String code, String name, String trackingUrlTemplate, String apiBaseUrl,
                                         String apiKeyConfigRef, Boolean manualSelectionAllowed,
                                         Boolean automaticSelection) {
    }

    public record CourierProviderResponse(UUID id, String code, String name, String trackingUrlTemplate,
                                          String apiBaseUrl, String apiKeyConfigRef,
                                          boolean manualSelectionAllowed, boolean automaticSelection,
                                          boolean active, UUID createdBy, Instant createdAt, Instant updatedAt) {
    }

    public record CourierRegionRequest(String state, String city, String pincodePrefix, BigDecimal baseCost,
                                       Integer etaMinDays, Integer etaMaxDays) {
    }

    public record CourierRegionResponse(UUID id, UUID courierId, String state, String city, String pincodePrefix,
                                        BigDecimal baseCost, int etaMinDays, int etaMaxDays, boolean active) {
    }

    public record CourierSelectionRequest(String state, String city, String pincode, String preferredProviderCode,
                                          String overrideProviderCode, Boolean includeManual) {
    }

    public record CourierSelectionResponse(CourierProviderResponse provider, CourierRegionResponse region,
                                           BigDecimal cost, Integer etaMinDays, Integer etaMaxDays,
                                           String rule, List<String> evaluatedProviderCodes) {
    }

    public record TrackingUpdateRequest(UUID shipmentId, String courierCode, String trackingNumber, String status,
                                        String location, String remarks, OffsetDateTime eventTime) {
    }

    public record TrackingEventResponse(UUID id, UUID shipmentId, String courierCode, String trackingNumber,
                                        String status, String location, String remarks, String source,
                                        Instant eventTime, UUID recordedBy, String trackingUrl) {
    }
}
