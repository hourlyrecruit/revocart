package com.revocart.operations.service.impl;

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

import com.revocart.operations.repository.StoreRepository;
import com.revocart.operations.service.StoreService;
import org.springframework.stereotype.Service;

@Service
public class StoreServiceImpl implements StoreService {

    private final StoreRepository repository;

    public StoreServiceImpl(StoreRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<StoreResponse> listActive(String city) {
            return repository.listActive(city);
        }

    @Override
    public List<StoreResponse> listAll() {
            return repository.listAll();
        }

    @Override
    public StoreResponse get(UUID id) {
            return repository.get(id);
        }

    @Override
    public List<SlotResponse> slots(UUID storeId, LocalDate date) {
            return repository.slots(storeId, date);
        }

    @Override
    public StoreResponse create(StoreRequest request) {
            return repository.create(request);
        }

    @Override
    public StoreResponse update(UUID id, StoreRequest request) {
            return repository.update(id, request);
        }

}
