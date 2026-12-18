package com.revocart.operations.service.impl;

import com.revocart.operations.dto.request.StoreRequest;
import com.revocart.operations.dto.response.SlotResponse;
import com.revocart.operations.dto.response.StoreResponse;
import org.springframework.stereotype.Service;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import com.revocart.operations.repository.StoreRepository;
import com.revocart.operations.service.StoreService;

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

    @Override
    public StoreResponse setActive(UUID id, boolean active) {
            return repository.setActive(id, active);
        }

}
