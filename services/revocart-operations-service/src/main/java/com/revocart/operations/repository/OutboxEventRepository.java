package com.revocart.operations.repository;

import com.revocart.operations.entity.OutboxEvent;

public interface OutboxEventRepository extends com.revocart.common.outbox.OutboxEventRepository<OutboxEvent> {
}