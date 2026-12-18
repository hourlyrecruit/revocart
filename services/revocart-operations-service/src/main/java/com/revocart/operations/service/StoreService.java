package com.revocart.operations.service;

import com.revocart.operations.dto.request.StoreRequest;
import com.revocart.operations.dto.response.SlotResponse;
import com.revocart.operations.dto.response.StoreResponse;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface StoreService {

    public List<StoreResponse> listActive(String city);

    public List<StoreResponse> listAll();

    public StoreResponse get(UUID id);

    public List<SlotResponse> slots(UUID storeId, LocalDate date);

    public StoreResponse create(StoreRequest request);

    public StoreResponse update(UUID id, StoreRequest request);

    public StoreResponse setActive(UUID id, boolean active);

}
