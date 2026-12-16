package com.revocart.operations.service;

import com.revocart.operations.dto.request.StoreRequest;
import com.revocart.operations.dto.response.SlotResponse;
import com.revocart.operations.dto.response.StoreResponse;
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

public interface StoreService {

    public List<StoreResponse> listActive(String city);

    public List<StoreResponse> listAll();

    public StoreResponse get(UUID id);

    public List<SlotResponse> slots(UUID storeId, LocalDate date);

    public StoreResponse create(StoreRequest request);

    public StoreResponse update(UUID id, StoreRequest request);

}
