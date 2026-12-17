
package com.revocart.inventoryrefurb.service.impl;

import com.revocart.inventoryrefurb.dto.request.InventorySearchRequest;
import com.revocart.inventoryrefurb.dto.response.InventorySearchPageResponse;
import com.revocart.inventoryrefurb.dto.response.InventorySearchResponse;
import com.revocart.inventoryrefurb.entity.InventoryBalance;
import com.revocart.inventoryrefurb.repository.InventoryBalanceRepository;
import com.revocart.inventoryrefurb.service.InventorySearchService;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

@Service
@Transactional(readOnly = true)
public class InventorySearchServiceImpl implements InventorySearchService {

    private final InventoryBalanceRepository balanceRepository;

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "id",
            "productId",
            "sku",
            "locationId",
            "productCondition",
            "quantityOnHand",
            "quantityReserved",
            "createdAt",
            "updatedAt"
    );

    public InventorySearchServiceImpl(
            InventoryBalanceRepository balanceRepository) {
        this.balanceRepository = balanceRepository;
    }

    @Override
    public InventorySearchPageResponse searchInventory(
            InventorySearchRequest request) {

        if (request == null) {
            throw new IllegalArgumentException(
                    "Search request is required"
            );
        }

        if (request.getPage() < 0) {
            throw new IllegalArgumentException(
                    "Page number cannot be negative"
            );
        }

        if (request.getSize() < 1 || request.getSize() > 100) {
            throw new IllegalArgumentException(
                    "Page size must be between 1 and 100"
            );
        }

        String sortBy = request.getSortBy();

        if (sortBy == null || sortBy.isBlank()) {
            sortBy = "updatedAt";
        }

        if (!ALLOWED_SORT_FIELDS.contains(sortBy)) {
            throw new IllegalArgumentException(
                    "Unsupported sort field: " + sortBy
            );
        }

        String direction = request.getSortDirection();

        Sort.Direction sortDirection;

        try {
            sortDirection = direction == null
                    ? Sort.Direction.DESC
                    : Sort.Direction.fromString(direction);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(
                    "Sort direction must be ASC or DESC"
            );
        }

        Pageable pageable = PageRequest.of(
                request.getPage(),
                request.getSize(),
                Sort.by(sortDirection, sortBy)
        );

        String sku = request.getSku();

        if (sku != null) {
            sku = sku.trim();

            if (sku.isBlank()) {
                sku = null;
            }
        }

        Page<InventoryBalance> result =
                balanceRepository.searchInventory(
                        request.getProductId(),
                        sku,
                        request.getLocationId(),
                        request.getProductCondition(),
                        pageable
                );

        List<InventorySearchResponse> content =
                result.getContent()
                        .stream()
                        .map(this::mapToResponse)
                        .toList();

        InventorySearchPageResponse response =
                new InventorySearchPageResponse();

        response.setContent(content);
        response.setPage(result.getNumber());
        response.setSize(result.getSize());
        response.setTotalElements(result.getTotalElements());
        response.setTotalPages(result.getTotalPages());
        response.setLast(result.isLast());

        return response;
    }

    private InventorySearchResponse mapToResponse(
            InventoryBalance balance) {

        InventorySearchResponse response =
                new InventorySearchResponse();

        response.setId(balance.getId());
        response.setProductId(balance.getProductId());
        response.setSku(balance.getSku());
        response.setLocationId(balance.getLocationId());
        response.setProductCondition(balance.getProductCondition());

        response.setQuantityOnHand(balance.getQuantityOnHand());
        response.setQuantityReserved(balance.getQuantityReserved());
        response.setAvailableQuantity(balance.getAvailableQuantity());

        response.setCreatedAt(balance.getCreatedAt());
        response.setUpdatedAt(balance.getUpdatedAt());

        return response;
    }
}
