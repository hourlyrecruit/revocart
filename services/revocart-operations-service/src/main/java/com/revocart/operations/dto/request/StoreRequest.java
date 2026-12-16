package com.revocart.operations.dto.request;

import com.revocart.operations.dto.request.StoreRequest;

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

public record StoreRequest(String code, String name, String addressLine1, String addressLine2,
                               String city, String state, String pincode, String phone, String email,
                               String workingDays, LocalTime openTime, LocalTime closeTime,
                               Integer slotDurationMinutes, Integer maxBookingsPerSlot,
                               BigDecimal latitude, BigDecimal longitude, Boolean active) {
    }
