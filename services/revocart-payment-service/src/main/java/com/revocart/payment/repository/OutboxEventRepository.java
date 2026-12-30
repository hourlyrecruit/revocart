package com.revocart.payment.repository;

import com.revocart.payment.entity.OutboxEvent;

public interface OutboxEventRepository extends com.revocart.common.outbox.OutboxEventRepository<OutboxEvent> {
}