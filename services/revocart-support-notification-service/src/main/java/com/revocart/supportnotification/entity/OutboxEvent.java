package com.revocart.supportnotification.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "outbox_events")
public class OutboxEvent extends com.revocart.common.outbox.OutboxEvent {
}
