package com.revocart.operations.service;

import com.revocart.operations.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class StoreService {

    private final JdbcTemplate jdbc;

    public StoreService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public List<StoreResponse> listActive(String city) {
        if (city == null || city.isBlank()) {
            return jdbc.query("SELECT * FROM stores WHERE active = TRUE ORDER BY city, name",
                    (rs, n) -> mapStore(rs));
        }
        return jdbc.query("SELECT * FROM stores WHERE active = TRUE AND LOWER(city) = LOWER(?) ORDER BY name",
                (rs, n) -> mapStore(rs), city.trim());
    }

    @Transactional(readOnly = true)
    public List<StoreResponse> listAll() {
        return jdbc.query("SELECT * FROM stores ORDER BY city, name", (rs, n) -> mapStore(rs));
    }

    @Transactional(readOnly = true)
    public StoreResponse get(UUID id) {
        List<StoreResponse> rows = jdbc.query("SELECT * FROM stores WHERE id = ?", (rs, n) -> mapStore(rs), id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "STORE_NOT_FOUND", "Store was not found.");
        }
        return rows.get(0);
    }

    @Transactional(readOnly = true)
    public List<SlotResponse> slots(UUID storeId, LocalDate date) {
        StoreResponse store = get(storeId);
        if (!store.active()) {
            return List.of();
        }
        if (!isWorkingDay(store.workingDays(), date.getDayOfWeek())) {
            return List.of();
        }
        List<SlotResponse> slots = new ArrayList<>();
        LocalTime cursor = store.openTime();
        ZoneId zone = ZoneId.of("Asia/Kolkata");
        while (!cursor.plusMinutes(store.slotDurationMinutes()).isAfter(store.closeTime())) {
            ZonedDateTime start = date.atTime(cursor).atZone(zone);
            ZonedDateTime end = start.plusMinutes(store.slotDurationMinutes());
            int booked = countStoreOverlap(storeId, start.toInstant().toEpochMilli(), end.toInstant().toEpochMilli());
            int remaining = Math.max(0, store.maxBookingsPerSlot() - booked);
            slots.add(new SlotResponse(start.toInstant(), end.toInstant(), remaining > 0, remaining));
            cursor = cursor.plusMinutes(store.slotDurationMinutes());
        }
        return slots;
    }

    @Transactional
    public StoreResponse create(StoreRequest request) {
        validate(request);
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO stores (id, code, name, address_line1, address_line2, city, state, pincode,
                                    phone, email, working_days, open_time, close_time,
                                    slot_duration_minutes, max_bookings_per_slot, latitude, longitude,
                                    active, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW(), NOW())
                """,
                id, request.code().trim().toUpperCase(Locale.ROOT), request.name().trim(),
                request.addressLine1().trim(), blankToNull(request.addressLine2()), request.city().trim(),
                request.state().trim(), request.pincode().trim(), request.phone().trim(),
                blankToNull(request.email()),
                request.workingDays() == null || request.workingDays().isBlank()
                        ? "MON,TUE,WED,THU,FRI,SAT" : normalizeDays(request.workingDays()),
                request.openTime() == null ? LocalTime.of(10, 0) : request.openTime(),
                request.closeTime() == null ? LocalTime.of(19, 0) : request.closeTime(),
                request.slotDurationMinutes() == null ? 60 : request.slotDurationMinutes(),
                request.maxBookingsPerSlot() == null ? 1 : request.maxBookingsPerSlot(),
                request.latitude(), request.longitude(), request.active() == null || request.active());
        return get(id);
    }

    @Transactional
    public StoreResponse update(UUID id, StoreRequest request) {
        get(id);
        validate(request);
        jdbc.update("""
                UPDATE stores SET code = ?, name = ?, address_line1 = ?, address_line2 = ?, city = ?,
                    state = ?, pincode = ?, phone = ?, email = ?, working_days = ?, open_time = ?,
                    close_time = ?, slot_duration_minutes = ?, max_bookings_per_slot = ?,
                    latitude = ?, longitude = ?, active = ?, updated_at = NOW()
                WHERE id = ?
                """,
                request.code().trim().toUpperCase(Locale.ROOT), request.name().trim(),
                request.addressLine1().trim(), blankToNull(request.addressLine2()), request.city().trim(),
                request.state().trim(), request.pincode().trim(), request.phone().trim(),
                blankToNull(request.email()),
                request.workingDays() == null || request.workingDays().isBlank()
                        ? "MON,TUE,WED,THU,FRI,SAT" : normalizeDays(request.workingDays()),
                request.openTime() == null ? LocalTime.of(10, 0) : request.openTime(),
                request.closeTime() == null ? LocalTime.of(19, 0) : request.closeTime(),
                request.slotDurationMinutes() == null ? 60 : request.slotDurationMinutes(),
                request.maxBookingsPerSlot() == null ? 1 : request.maxBookingsPerSlot(),
                request.latitude(), request.longitude(), request.active() == null || request.active(), id);
        return get(id);
    }

    private void validate(StoreRequest request) {
        if (request == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Store details are required.");
        }
        require(request.code(), "Store code is required.");
        require(request.name(), "Store name is required.");
        require(request.addressLine1(), "Address is required.");
        require(request.city(), "City is required.");
        require(request.state(), "State is required.");
        require(request.pincode(), "Pincode is required.");
        require(request.phone(), "Phone is required.");
        LocalTime open = request.openTime() == null ? LocalTime.of(10, 0) : request.openTime();
        LocalTime close = request.closeTime() == null ? LocalTime.of(19, 0) : request.closeTime();
        if (!close.isAfter(open)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_STORE_HOURS", "Closing time must be after opening time.");
        }
        if (request.slotDurationMinutes() != null && request.slotDurationMinutes() <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SLOT_DURATION", "Slot duration must be positive.");
        }
        if (request.maxBookingsPerSlot() != null && request.maxBookingsPerSlot() <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CAPACITY", "Slot capacity must be positive.");
        }
    }

    private void require(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", message);
        }
    }

    private int countStoreOverlap(UUID storeId, long start, long end) {
        Long count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM appointments
                WHERE store_id = ? AND status = 'SCHEDULED'
                  AND scheduled_start < to_timestamp(? / 1000.0)
                  AND scheduled_end > to_timestamp(? / 1000.0)
                """, Long.class, storeId, end, start);
        return count == null ? 0 : count.intValue();
    }

    private boolean isWorkingDay(String workingDays, DayOfWeek day) {
        String shortCode = switch (day) {
            case MONDAY -> "MON";
            case TUESDAY -> "TUE";
            case WEDNESDAY -> "WED";
            case THURSDAY -> "THU";
            case FRIDAY -> "FRI";
            case SATURDAY -> "SAT";
            case SUNDAY -> "SUN";
        };
        if (workingDays == null) {
            return true;
        }
        return Set.of(workingDays.toUpperCase(Locale.ROOT).split(",")).contains(shortCode);
    }

    private String normalizeDays(String workingDays) {
        return java.util.Arrays.stream(workingDays.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .map(s -> s.toUpperCase(Locale.ROOT))
                .collect(Collectors.joining(","));
    }

    private StoreResponse mapStore(ResultSet rs) throws SQLException {
        BigDecimal lat = rs.getBigDecimal("latitude");
        BigDecimal lon = rs.getBigDecimal("longitude");
        return new StoreResponse(
                rs.getObject("id", UUID.class),
                rs.getString("code"),
                rs.getString("name"),
                rs.getString("address_line1"),
                rs.getString("address_line2"),
                rs.getString("city"),
                rs.getString("state"),
                rs.getString("pincode"),
                rs.getString("phone"),
                rs.getString("email"),
                rs.getString("working_days"),
                rs.getObject("open_time", LocalTime.class),
                rs.getObject("close_time", LocalTime.class),
                rs.getInt("slot_duration_minutes"),
                rs.getInt("max_bookings_per_slot"),
                lat,
                lon,
                rs.getBoolean("active")
        );
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public record StoreRequest(String code, String name, String addressLine1, String addressLine2,
                               String city, String state, String pincode, String phone, String email,
                               String workingDays, LocalTime openTime, LocalTime closeTime,
                               Integer slotDurationMinutes, Integer maxBookingsPerSlot,
                               BigDecimal latitude, BigDecimal longitude, Boolean active) {
    }

    public record StoreResponse(UUID id, String code, String name, String addressLine1, String addressLine2,
                                String city, String state, String pincode, String phone, String email,
                                String workingDays, LocalTime openTime, LocalTime closeTime,
                                int slotDurationMinutes, int maxBookingsPerSlot,
                                BigDecimal latitude, BigDecimal longitude, boolean active) {
    }

    public record SlotResponse(java.time.Instant start, java.time.Instant end, boolean available, int remaining) {
    }
}
