package com.revocart.operations.dto.response;

import com.revocart.operations.dto.response.AppointmentResponse;
import com.revocart.operations.dto.response.HistoryResponse;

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

public record AppointmentResponse(UUID id, UUID sellingRequestId, String sellingRequestReference,
                                      UUID customerId, String customerName, String customerPhone,
                                      UUID storeId, String storeName, String storeCity, String storeAddress,
                                      String storePhone, String visitType, String status,
                                      Instant scheduledStart, Instant scheduledEnd,
                                      String addressLine1, String addressLine2, String city, String state,
                                      String pincode, String notes, int rescheduleCount,
                                      String cancellationReason, Instant createdAt, Instant updatedAt,
                                      List<HistoryResponse> history) {
    }
