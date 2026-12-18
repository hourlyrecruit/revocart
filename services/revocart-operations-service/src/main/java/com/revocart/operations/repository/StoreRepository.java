package com.revocart.operations.repository;

import com.revocart.operations.dto.request.StoreRequest;
import com.revocart.operations.dto.response.SlotResponse;
import com.revocart.operations.dto.response.StoreResponse;

import com.revocart.operations.exception.ApiException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.Tuple;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Time;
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
public class StoreRepository {

    private final EntityManager em;

    public StoreRepository(EntityManager em) {
        this.em = em;
    }

    @Transactional(readOnly = true)
    public List<StoreResponse> listActive(String city) {
        List<Tuple> rows;
        if (city == null || city.isBlank()) {
            rows = queryTuples("SELECT * FROM stores WHERE active = TRUE ORDER BY city, name");
        } else {
            rows = queryTuples("SELECT * FROM stores WHERE active = TRUE AND LOWER(city) = LOWER(?) ORDER BY name", city.trim());
        }
        List<StoreResponse> result = new ArrayList<>();
        for (Tuple t : rows) result.add(mapStore(t));
        return result;
    }

    @Transactional(readOnly = true)
    public List<StoreResponse> listAll() {
        List<Tuple> rows = queryTuples("SELECT * FROM stores ORDER BY city, name");
        List<StoreResponse> result = new ArrayList<>();
        for (Tuple t : rows) result.add(mapStore(t));
        return result;
    }

    @Transactional(readOnly = true)
    public StoreResponse get(UUID id) {
        List<Tuple> rows = queryTuples("SELECT * FROM stores WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "STORE_NOT_FOUND", "Store was not found.");
        }
        return mapStore(rows.get(0));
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
        em.createNativeQuery("""
                INSERT INTO stores (id, code, name, address_line1, address_line2, city, state, pincode,
                                    phone, email, working_days, open_time, close_time,
                                    slot_duration_minutes, max_bookings_per_slot, latitude, longitude,
                                    active, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW(), NOW())
                """)
                .setParameter(1, id)
                .setParameter(2, request.code().trim().toUpperCase(Locale.ROOT))
                .setParameter(3, request.name().trim())
                .setParameter(4, request.addressLine1().trim())
                .setParameter(5, blankToNull(request.addressLine2()))
                .setParameter(6, request.city().trim())
                .setParameter(7, request.state().trim())
                .setParameter(8, request.pincode().trim())
                .setParameter(9, request.phone().trim())
                .setParameter(10, blankToNull(request.email()))
                .setParameter(11, request.workingDays() == null || request.workingDays().isBlank()
                        ? "MON,TUE,WED,THU,FRI,SAT" : normalizeDays(request.workingDays()))
                .setParameter(12, request.openTime() == null ? LocalTime.of(10, 0) : request.openTime())
                .setParameter(13, request.closeTime() == null ? LocalTime.of(19, 0) : request.closeTime())
                .setParameter(14, request.slotDurationMinutes() == null ? 60 : request.slotDurationMinutes())
                .setParameter(15, request.maxBookingsPerSlot() == null ? 1 : request.maxBookingsPerSlot())
                .setParameter(16, request.latitude())
                .setParameter(17, request.longitude())
                .setParameter(18, request.active() == null || request.active())
                .executeUpdate();
        return get(id);
    }

    @Transactional
    public StoreResponse update(UUID id, StoreRequest request) {
        get(id);
        validate(request);
        em.createNativeQuery("""
                UPDATE stores SET code = ?, name = ?, address_line1 = ?, address_line2 = ?, city = ?,
                    state = ?, pincode = ?, phone = ?, email = ?, working_days = ?, open_time = ?,
                    close_time = ?, slot_duration_minutes = ?, max_bookings_per_slot = ?,
                    latitude = ?, longitude = ?, active = ?, updated_at = NOW()
                WHERE id = ?
                """)
                .setParameter(1, request.code().trim().toUpperCase(Locale.ROOT))
                .setParameter(2, request.name().trim())
                .setParameter(3, request.addressLine1().trim())
                .setParameter(4, blankToNull(request.addressLine2()))
                .setParameter(5, request.city().trim())
                .setParameter(6, request.state().trim())
                .setParameter(7, request.pincode().trim())
                .setParameter(8, request.phone().trim())
                .setParameter(9, blankToNull(request.email()))
                .setParameter(10, request.workingDays() == null || request.workingDays().isBlank()
                        ? "MON,TUE,WED,THU,FRI,SAT" : normalizeDays(request.workingDays()))
                .setParameter(11, request.openTime() == null ? LocalTime.of(10, 0) : request.openTime())
                .setParameter(12, request.closeTime() == null ? LocalTime.of(19, 0) : request.closeTime())
                .setParameter(13, request.slotDurationMinutes() == null ? 60 : request.slotDurationMinutes())
                .setParameter(14, request.maxBookingsPerSlot() == null ? 1 : request.maxBookingsPerSlot())
                .setParameter(15, request.latitude())
                .setParameter(16, request.longitude())
                .setParameter(17, request.active() == null || request.active())
                .setParameter(18, id)
                .executeUpdate();
        return get(id);
    }

    @Transactional
    public StoreResponse setActive(UUID id, boolean active) {
        get(id);
        em.createNativeQuery("UPDATE stores SET active = ?, updated_at = NOW() WHERE id = ?")
                .setParameter(1, active).setParameter(2, id).executeUpdate();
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
        Query q = em.createNativeQuery("""
                SELECT COUNT(*) FROM appointments
                WHERE store_id = ? AND status = 'SCHEDULED'
                  AND scheduled_start < to_timestamp(? / 1000.0)
                  AND scheduled_end > to_timestamp(? / 1000.0)
                """);
        q.setParameter(1, storeId).setParameter(2, (double) end).setParameter(3, (double) start);
        Object c = q.getSingleResult();
        return c == null ? 0 : ((Number) c).intValue();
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

    private StoreResponse mapStore(Tuple t) {
        Object lat = t.get("latitude");
        Object lon = t.get("longitude");
        Object openTime = t.get("open_time");
        Object closeTime = t.get("close_time");
        LocalTime open = openTime instanceof LocalTime lt ? lt
                : openTime instanceof Time tm ? tm.toLocalTime() : null;
        LocalTime close = closeTime instanceof LocalTime lt ? lt
                : closeTime instanceof Time tm ? tm.toLocalTime() : null;
        return new StoreResponse(
                t.get("id", UUID.class),
                t.get("code", String.class),
                t.get("name", String.class),
                t.get("address_line1", String.class),
                t.get("address_line2", String.class),
                t.get("city", String.class),
                t.get("state", String.class),
                t.get("pincode", String.class),
                t.get("phone", String.class),
                t.get("email", String.class),
                t.get("working_days", String.class),
                open,
                close,
                ((Number) t.get("slot_duration_minutes")).intValue(),
                ((Number) t.get("max_bookings_per_slot")).intValue(),
                lat instanceof BigDecimal bd ? bd : lat == null ? null : new BigDecimal(String.valueOf(lat)),
                lon instanceof BigDecimal bd ? bd : lon == null ? null : new BigDecimal(String.valueOf(lon)),
                Boolean.TRUE.equals(t.get("active"))
        );
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    @SuppressWarnings("unchecked")
    private List<Tuple> queryTuples(String sql, Object... params) {
        Query q = em.createNativeQuery(sql, Tuple.class);
        for (int i = 0; i < params.length; i++) q.setParameter(i + 1, params[i]);
        return q.getResultList();
    }
}
