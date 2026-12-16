package com.revocart.operations.dto.request;

import com.revocart.operations.dto.request.UpsertAppointmentRequest;

import com.revocart.operations.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public record UpsertAppointmentRequest(UUID sellingRequestId, String sellingRequestReference,
                                           UUID customerId, String customerName, String customerPhone,
                                           String visitType, Instant scheduledStart, Instant scheduledEnd,
                                           UUID storeId, String addressLine1, String addressLine2,
                                           String city, String state, String pincode, String notes,
                                           String reason, UUID actorId, String actorRole) {
    }
