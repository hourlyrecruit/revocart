package com.revocart.catalogsearch.service.impl;

import com.revocart.catalogsearch.dto.response.WishlistItemResponse;
import com.revocart.catalogsearch.repository.WishlistRepository;
import com.revocart.catalogsearch.service.WishlistService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class WishlistServiceImpl implements WishlistService {

    private final WishlistRepository repository;

    public WishlistServiceImpl(WishlistRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<WishlistItemResponse> list(UUID userId) {
        return repository.list(userId);
    }

    @Override
    @Transactional
    public WishlistItemResponse add(UUID userId, UUID productId) {
        return repository.add(userId, productId);
    }

    @Override
    @Transactional
    public void remove(UUID userId, UUID productId) {
        repository.remove(userId, productId);
    }
}
