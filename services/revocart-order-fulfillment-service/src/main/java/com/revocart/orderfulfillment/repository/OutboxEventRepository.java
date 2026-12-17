package com.revocart.orderfulfillment.repository;

import com.revocart.orderfulfillment.entity.OutboxEvent;

public interface OutboxEventRepository extends com.revocart.common.outbox.OutboxEventRepository<OutboxEvent> {
}