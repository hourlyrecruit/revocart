
package com.revocart.catalogsearch.event.producer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.revocart.catalogsearch.entity.OutboxEvent;
import com.revocart.catalogsearch.event.dto.ProductPublishedEvent;
import com.revocart.catalogsearch.event.dto.ProductUpdatedEvent;
import com.revocart.catalogsearch.event.dto.ProductUnpublishedEvent;
import com.revocart.catalogsearch.repository.OutboxEventRepository;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Component
public class CatalogEventPublisher {

    private static final String CATALOG_TOPIC =
            "revocart.catalog.product.v1";

    private static final String AGGREGATE_TYPE =
            "CATALOG_PRODUCT";

    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    public CatalogEventPublisher(
            OutboxEventRepository outboxEventRepository,
            ObjectMapper objectMapper
    ) {
        this.outboxEventRepository = outboxEventRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void publishProductPublished(ProductPublishedEvent event) {

        saveEvent(
                event.productId(),
                "ProductPublished",
                event
        );
    }

    @Transactional
    public void publishProductUpdated(ProductUpdatedEvent event) {

        saveEvent(
                event.productId(),
                "ProductUpdated",
                event
        );
    }

    @Transactional
    public void publishProductUnpublished(ProductUnpublishedEvent event) {

        saveEvent(
                event.productId(),
                "ProductUnpublished",
                event
        );
    }

    private void saveEvent(
            UUID productId,
            String eventType,
            Object event
    ) {

        try {
            String payload = objectMapper.writeValueAsString(event);

            OutboxEvent outboxEvent = new OutboxEvent(
                    AGGREGATE_TYPE,
                    productId,
                    eventType,
                    CATALOG_TOPIC,
                    payload
            );

            outboxEventRepository.save(outboxEvent);

        } catch (JsonProcessingException exception) {

            throw new IllegalStateException(
                    "Failed to serialize catalog event: " + eventType,
                    exception
            );
        }
    }
}
