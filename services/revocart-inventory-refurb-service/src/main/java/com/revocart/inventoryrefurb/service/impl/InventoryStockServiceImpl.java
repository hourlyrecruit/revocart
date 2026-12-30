package com.revocart.inventoryrefurb.service.impl;

import com.revocart.inventoryrefurb.dto.request.ProductConfigRequest;
import com.revocart.inventoryrefurb.dto.request.QuantityReceiptRequest;
import com.revocart.inventoryrefurb.dto.request.ReservationItemRequest;
import com.revocart.inventoryrefurb.dto.request.ReservationRequest;
import com.revocart.inventoryrefurb.dto.request.StockAdjustmentRequest;
import com.revocart.inventoryrefurb.dto.request.StockTransferRequest;
import com.revocart.inventoryrefurb.dto.request.ThresholdRequest;
import com.revocart.inventoryrefurb.dto.response.AvailabilityResponse;
import com.revocart.inventoryrefurb.dto.response.ProductConfigResponse;
import com.revocart.inventoryrefurb.dto.response.QuantityReceiptResponse;
import com.revocart.inventoryrefurb.dto.response.ReservationResponse;
import com.revocart.inventoryrefurb.dto.response.StockItemResponse;
import com.revocart.inventoryrefurb.dto.response.StockTransferResponse;
import com.revocart.inventoryrefurb.entity.InventoryDevice;
import com.revocart.inventoryrefurb.entity.InventoryMovement;
import com.revocart.inventoryrefurb.entity.InventoryProductConfig;
import com.revocart.inventoryrefurb.entity.InventoryReservation;
import com.revocart.inventoryrefurb.entity.InventoryReservationItem;
import com.revocart.inventoryrefurb.entity.InventoryStockItem;
import com.revocart.inventoryrefurb.entity.InventoryStockMovement;
import com.revocart.inventoryrefurb.entity.InventoryStockTransfer;
import com.revocart.inventoryrefurb.entity.SupplierStockReceipt;
import com.revocart.inventoryrefurb.entity.Warehouse;
import com.revocart.inventoryrefurb.exception.ApiException;
import com.revocart.inventoryrefurb.mapper.ReservationMapper;
import com.revocart.inventoryrefurb.mapper.StockMapper;
import com.revocart.inventoryrefurb.repository.InventoryDeviceRepository;
import com.revocart.inventoryrefurb.repository.InventoryMovementRepository;
import com.revocart.inventoryrefurb.repository.InventoryProductConfigRepository;
import com.revocart.inventoryrefurb.repository.InventoryReservationItemRepository;
import com.revocart.inventoryrefurb.repository.InventoryReservationRepository;
import com.revocart.inventoryrefurb.repository.InventoryStockItemRepository;
import com.revocart.inventoryrefurb.repository.InventoryStockMovementRepository;
import com.revocart.inventoryrefurb.repository.InventoryStockTransferRepository;
import com.revocart.inventoryrefurb.repository.SupplierStockReceiptRepository;
import com.revocart.inventoryrefurb.repository.WarehouseRepository;
import com.revocart.inventoryrefurb.event.producer.OutboxService;
import com.revocart.inventoryrefurb.service.InventoryStatus;
import com.revocart.inventoryrefurb.service.InventoryStockService;
import jakarta.persistence.criteria.Predicate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class InventoryStockServiceImpl implements InventoryStockService {

    private static final Set<String> REFERENCE_TYPES = Set.of("CHECKOUT", "ORDER");
    private static final Set<String> INVENTORY_MODELS = Set.of("SERIALIZED", "QUANTITY");
    private static final DateTimeFormatter REF_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final WarehouseRepository warehouseRepository;
    private final SupplierStockReceiptRepository receiptRepository;
    private final InventoryStockItemRepository stockItemRepository;
    private final InventoryStockMovementRepository stockMovementRepository;
    private final InventoryStockTransferRepository stockTransferRepository;
    private final InventoryReservationRepository reservationRepository;
    private final InventoryReservationItemRepository reservationItemRepository;
    private final InventoryDeviceRepository deviceRepository;
    private final InventoryMovementRepository deviceMovementRepository;
    private final InventoryProductConfigRepository productConfigRepository;
    private final StockMapper stockMapper;
    private final ReservationMapper reservationMapper;
    private final OutboxService outboxService;
    private final Duration reservationTtl;

    public InventoryStockServiceImpl(
            WarehouseRepository warehouseRepository,
            SupplierStockReceiptRepository receiptRepository,
            InventoryStockItemRepository stockItemRepository,
            InventoryStockMovementRepository stockMovementRepository,
            InventoryStockTransferRepository stockTransferRepository,
            InventoryReservationRepository reservationRepository,
            InventoryReservationItemRepository reservationItemRepository,
            InventoryDeviceRepository deviceRepository,
            InventoryMovementRepository deviceMovementRepository,
            InventoryProductConfigRepository productConfigRepository,
            StockMapper stockMapper,
            ReservationMapper reservationMapper,
            OutboxService outboxService,
            @Value("${revocart.inventory.reservation-ttl:PT15M}") Duration reservationTtl) {
        this.warehouseRepository = warehouseRepository;
        this.receiptRepository = receiptRepository;
        this.stockItemRepository = stockItemRepository;
        this.stockMovementRepository = stockMovementRepository;
        this.stockTransferRepository = stockTransferRepository;
        this.reservationRepository = reservationRepository;
        this.reservationItemRepository = reservationItemRepository;
        this.deviceRepository = deviceRepository;
        this.deviceMovementRepository = deviceMovementRepository;
        this.productConfigRepository = productConfigRepository;
        this.stockMapper = stockMapper;
        this.reservationMapper = reservationMapper;
        this.outboxService = outboxService;
        this.reservationTtl = reservationTtl == null || reservationTtl.isNegative() || reservationTtl.isZero()
                ? Duration.ofMinutes(15) : reservationTtl;
    }

    // ------------------------------------------------------------------ Availability

    @Override
    @Transactional(readOnly = true)
    public AvailabilityResponse availability(UUID catalogProductId, UUID storeId) {
        if (catalogProductId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CATALOG_PRODUCT_REQUIRED",
                    "A catalog product id is required.");
        }
        String model = productModel(catalogProductId);

        long serializedAvailable;
        long serializedReserved;
        long serializedTracked;
        List<InventoryStockItem> stockRows;
        if (storeId == null) {
            serializedAvailable = deviceRepository.countByCatalogProductIdAndStatus(
                    catalogProductId, InventoryStatus.AVAILABLE);
            serializedReserved = deviceRepository.countByCatalogProductIdAndStatus(
                    catalogProductId, InventoryStatus.RESERVED);
            serializedTracked = deviceRepository.countByCatalogProductIdAndStatusNot(
                    catalogProductId, InventoryStatus.SCRAPPED);
            stockRows = stockItemRepository.findByCatalogProductId(catalogProductId);
        } else {
            serializedAvailable = deviceRepository.countByCatalogProductIdAndStatusForStore(
                    catalogProductId, InventoryStatus.AVAILABLE, storeId);
            serializedReserved = deviceRepository.countByCatalogProductIdAndStatusForStore(
                    catalogProductId, InventoryStatus.RESERVED, storeId);
            serializedTracked = deviceRepository.countByCatalogProductIdAndStatusNotForStore(
                    catalogProductId, InventoryStatus.SCRAPPED, storeId);
            stockRows = stockItemRepository.findByProductAndStore(catalogProductId, storeId);
        }

        long onHand = stockRows.stream().mapToLong(InventoryStockItem::getOnHandQuantity).sum();
        long quantityReserved = stockRows.stream().mapToLong(InventoryStockItem::getReservedQuantity).sum();
        long quantityAvailable = Math.max(0, onHand - quantityReserved);
        long availableUnits = serializedAvailable + quantityAvailable;

        return new AvailabilityResponse(
                catalogProductId,
                storeId,
                availableUnits,
                serializedReserved + quantityReserved,
                serializedTracked + onHand,
                serializedAvailable,
                serializedReserved,
                onHand,
                quantityReserved,
                quantityAvailable,
                model,
                availableUnits > 0
        );
    }

    @Override
    @Transactional(readOnly = true)
    public List<AvailabilityResponse> availabilityFor(List<UUID> productIds, UUID storeId) {
        if (productIds == null || productIds.isEmpty()) {
            return List.of();
        }
        List<AvailabilityResponse> result = new ArrayList<>();
        for (UUID productId : productIds) {
            result.add(availability(productId, storeId));
        }
        return result;
    }

    // ------------------------------------------------------------------ Reservations

    @Override
    @Transactional
    public ReservationResponse reserve(ReservationRequest request) {
        if (request == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Reservation request is required.");
        }
        String reference = request.reservationReference() == null || request.reservationReference().isBlank()
                ? "RES-" + LocalDate.now().format(REF_DATE) + "-"
                + UUID.randomUUID().toString().substring(0, 12).toUpperCase(Locale.ROOT)
                : request.reservationReference().trim();
        if (reference.length() > 64) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Reservation reference must be 64 characters or fewer.");
        }
        String referenceType = request.referenceType() == null ? ""
                : request.referenceType().trim().toUpperCase(Locale.ROOT);
        if (!REFERENCE_TYPES.contains(referenceType)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REFERENCE_TYPE",
                    "Reservation reference type must be CHECKOUT or ORDER.");
        }
        if (request.items() == null || request.items().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "At least one reservation item is required.");
        }

        var existing = reservationRepository.findByReservationReference(reference);
        if (existing.isPresent()) {
            InventoryReservation current = existing.get();
            // Checkout retries are idempotent by reservation reference while it is still usable.
            if ("COMMITTED".equals(current.getStatus())) {
                return loadReservation(reference);
            }
            if ("ACTIVE".equals(current.getStatus()) && current.getExpiresAt() != null
                    && current.getExpiresAt().isAfter(Instant.now())) {
                return loadReservation(reference);
            }
            // An expired reference is not reusable: the expiry job releases the stock.
            throw new ApiException(HttpStatus.CONFLICT, "RESERVATION_NOT_ACTIVE",
                    "This reservation reference is no longer active. Start checkout again.");
        }

        releaseExpiredInternal();

        Instant now = Instant.now();
        Instant expiresAt = request.expiresAt() == null ? now.plus(reservationTtl) : request.expiresAt();
        if (!expiresAt.isAfter(now)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_RESERVATION_EXPIRY",
                    "Reservation expiry must be in the future.");
        }

        UUID reservationId = UUID.randomUUID();
        InventoryReservation reservation = new InventoryReservation();
        reservation.setId(reservationId);
        reservation.setReservationReference(reference);
        reservation.setReferenceType(referenceType);
        reservation.setReferenceId(request.referenceId());
        reservation.setCustomerId(request.customerId());
        reservation.setStatus("ACTIVE");
        reservation.setExpiresAt(expiresAt);
        try {
            reservationRepository.saveAndFlush(reservation);
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(HttpStatus.CONFLICT, "RESERVATION_CONFLICT",
                    "Reservation changed concurrently. Retry checkout.");
        }

        for (ReservationItemRequest item : request.items()) {
            if (item == null || item.catalogProductId() == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                        "Every reservation item requires a catalog product id.");
            }
            int quantity = item.quantity() == null ? 0 : item.quantity();
            if (quantity < 1 || quantity > 10_000) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_QUANTITY",
                        "Reservation quantity must be between 1 and 10000.");
            }
            String model = productModel(item.catalogProductId());
            if ("SERIALIZED".equals(model)) {
                reserveSerialized(reservationId, reference, request.storeId(), item, quantity);
            } else {
                reserveQuantity(reservationId, reference, request.storeId(), item, quantity);
            }
        }
        ReservationResponse reserved = loadReservation(reference);
        enqueueReservationEvent("ReservationCreated", reference, Map.of("reservationReference", reference,
                "referenceType", referenceType, "status", "ACTIVE"));
        return reserved;
    }

    @Override
    @Transactional(readOnly = true)
    public ReservationResponse getReservation(String reservationReference) {
        return loadReservation(reservationReference);
    }

    @Override
    @Transactional
    public ReservationResponse releaseReservation(String reservationReference, String reason, UUID actorId) {
        return releaseInternal(reservationReference, reason, actorId, false);
    }

    @Override
    @Transactional
    public ReservationResponse commitReservation(String reservationReference, String reason, UUID actorId) {
        InventoryReservation header = lockReservation(reservationReference);
        if ("COMMITTED".equals(header.getStatus())) {
            return loadReservation(reservationReference);
        }
        if (!"ACTIVE".equals(header.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "RESERVATION_NOT_ACTIVE",
                    "Only an active reservation can be committed.");
        }
        List<InventoryReservationItem> items = loadItems(header.getId());
        for (InventoryReservationItem item : items) {
            if ("QUANTITY".equals(item.getLineType())) {
                InventoryStockItem row = lockStockItem(item.getStockItemId());
                if (row == null || row.getReservedQuantity() < item.getQuantity()) {
                    throw new ApiException(HttpStatus.CONFLICT, "RESERVATION_STOCK_MISMATCH",
                            "Reserved stock no longer matches the reservation.");
                }
                int onHandAfter = row.getOnHandQuantity() - item.getQuantity();
                int reservedAfter = row.getReservedQuantity() - item.getQuantity();
                if (onHandAfter < 0 || reservedAfter < 0) {
                    throw new ApiException(HttpStatus.CONFLICT, "RESERVATION_STOCK_MISMATCH",
                            "Reserved stock is inconsistent.");
                }
                row.setOnHandQuantity(onHandAfter);
                row.setReservedQuantity(reservedAfter);
                stockItemRepository.save(row);
                insertStockMovement(row.getId(), "SALE", -item.getQuantity(), -item.getQuantity(),
                        onHandAfter, reservedAfter, "RESERVATION", header.getId(),
                        reason == null || reason.isBlank() ? "Reservation committed for sale." : reason,
                        actorId, actorRole(actorId));
            } else {
                InventoryDevice device = deviceRepository.findByIdForUpdate(item.getInventoryDeviceId())
                        .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "RESERVATION_STOCK_MISMATCH",
                                "Reserved device is no longer available for commit."));
                if (!InventoryStatus.RESERVED.equals(device.getStatus())
                        || !header.getId().equals(device.getReservedByReservationId())) {
                    throw new ApiException(HttpStatus.CONFLICT, "RESERVATION_STOCK_MISMATCH",
                            "Reserved device is no longer available for commit.");
                }
                device.setStatus(InventoryStatus.SOLD);
                deviceRepository.save(device);
                insertDeviceMovement(item.getInventoryDeviceId(), "SOLD", InventoryStatus.RESERVED,
                        InventoryStatus.SOLD, reason == null || reason.isBlank()
                                ? "Serialized unit sold through reservation." : reason,
                        actorId, actorRole(actorId), header.getId());
            }
        }
        header.setStatus("COMMITTED");
        header.setCommittedAt(Instant.now());
        reservationRepository.saveAndFlush(header);
        enqueueReservationEvent("ReservationCommitted", reservationReference,
                Map.of("reservationReference", reservationReference, "status", "COMMITTED"));
        return loadReservation(reservationReference);
    }

    @Override
    @Transactional
    public int expireOverdueReservations() {
        return releaseExpiredInternal();
    }

    // ------------------------------------------------------------------ Quantity stock commands

    @Override
    @Transactional
    public QuantityReceiptResponse receiveQuantityStock(UUID actorId, QuantityReceiptRequest request) {
        if (request == null || request.catalogProductId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "A catalog product is required for a quantity stock receipt.");
        }
        int quantity = request.quantity() == null ? 0 : request.quantity();
        if (quantity < 1 || quantity > 100_000) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_QUANTITY",
                    "Received quantity must be between 1 and 100000.");
        }
        UUID warehouseId = request.warehouseId() == null ? defaultWarehouseId() : request.warehouseId();
        requireActiveWarehouse(warehouseId);
        BigDecimal unitCost = request.unitCost() == null ? BigDecimal.ZERO : request.unitCost();
        if (unitCost.compareTo(BigDecimal.ZERO) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_COST", "Unit cost cannot be negative.");
        }
        String currency = normalizeCurrency(request.currency());
        String variantKey = normalizeVariantKey(request.variantKey());
        requireQuantityModel(request.catalogProductId());
        ensureQuantityProduct(request.catalogProductId());

        UUID receiptId = UUID.randomUUID();
        String receiptReference = "SUP-" + LocalDate.now().format(REF_DATE) + "-"
                + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        String supplierName = request.supplierName() == null || request.supplierName().isBlank()
                ? "Unspecified supplier" : request.supplierName().trim();
        SupplierStockReceipt receipt = new SupplierStockReceipt();
        receipt.setId(receiptId);
        receipt.setReceiptReference(receiptReference);
        receipt.setSupplierName(supplierName);
        receipt.setSupplierInvoiceReference(blankToNull(request.invoiceReference()));
        receipt.setWarehouseId(warehouseId);
        receipt.setReceivedBy(actorId == null ? UUID.fromString("00000000-0000-0000-0000-000000000000") : actorId);
        receipt.setNotes(blankToNull(request.notes()));
        receipt.setTotalUnits(quantity);
        receiptRepository.saveAndFlush(receipt);

        stockItemRepository.upsertQuantityReceipt(
                UUID.randomUUID(),
                request.catalogProductId(),
                variantKey,
                warehouseId,
                blankToNull(request.sku()),
                quantity,
                unitCost,
                currency);

        InventoryStockItem row = stockItemRepository
                .findByProductVariantWarehouseForUpdate(request.catalogProductId(), variantKey, warehouseId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "STOCK_ITEM_NOT_FOUND",
                        "Stock item was not found."));
        insertStockMovement(row.getId(), "RECEIVED", quantity, 0, row.getOnHandQuantity(),
                row.getReservedQuantity(), "SUPPLIER_RECEIPT", receiptId,
                "Quantity stock received from " + supplierName + " (" + receiptReference + ").",
                actorId, "ADMIN");
        return stockMapper.toQuantityReceiptResponse(row, receiptId, receiptReference, quantity, Instant.now());
    }

    @Override
    @Transactional
    public StockItemResponse adjustQuantityStock(UUID actorId, StockAdjustmentRequest request) {
        if (request == null || request.catalogProductId() == null || request.warehouseId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Catalog product, warehouse and adjustment quantity are required.");
        }
        int delta = request.quantityDelta() == null ? 0 : request.quantityDelta();
        if (delta == 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_STOCK_DELTA",
                    "Stock adjustment delta must be non-zero.");
        }
        String variantKey = normalizeVariantKey(request.variantKey());
        requireQuantityModel(request.catalogProductId());
        InventoryStockItem row = stockItemRepository
                .findByProductVariantWarehouseForUpdate(request.catalogProductId(), variantKey,
                        request.warehouseId())
                .orElse(null);
        if (row == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "STOCK_ITEM_NOT_FOUND",
                    "No stock item exists for this product, variant and location.");
        }
        int after = row.getOnHandQuantity() + delta;
        if (after < row.getReservedQuantity() || after < 0) {
            throw new ApiException(HttpStatus.CONFLICT, "INSUFFICIENT_STOCK",
                    "Adjustment would leave less on-hand stock than is reserved.");
        }
        row.setOnHandQuantity(after);
        if (request.unitCost() != null) {
            row.setLastUnitCost(request.unitCost());
        }
        stockItemRepository.save(row);
        insertStockMovement(row.getId(), "ADJUSTMENT", delta, 0, after, row.getReservedQuantity(),
                blankToNull(request.referenceType()),
                request.referenceId(),
                request.reason() == null || request.reason().isBlank()
                        ? "Manual stock adjustment." : request.reason().trim(),
                actorId, "ADMIN");
        return loadStockItemResponse(row.getId());
    }

    @Override
    @Transactional
    public StockTransferResponse transferQuantityStock(UUID actorId, StockTransferRequest request) {
        if (request == null || request.catalogProductId() == null
                || request.fromWarehouseId() == null || request.toWarehouseId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Catalog product, source location, destination location and quantity are required.");
        }
        if (request.fromWarehouseId().equals(request.toWarehouseId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "SAME_LOCATION",
                    "Source and destination inventory locations must differ.");
        }
        int quantity = request.quantity() == null ? 0 : request.quantity();
        if (quantity < 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_QUANTITY",
                    "Transfer quantity must be greater than zero.");
        }
        requireActiveWarehouse(request.fromWarehouseId());
        requireActiveWarehouse(request.toWarehouseId());
        requireQuantityModel(request.catalogProductId());
        String variantKey = normalizeVariantKey(request.variantKey());
        InventoryStockItem source = stockItemRepository
                .findByProductVariantWarehouseForUpdate(request.catalogProductId(), variantKey,
                        request.fromWarehouseId())
                .orElse(null);
        if (source == null || source.getOnHandQuantity() - source.getReservedQuantity() < quantity) {
            throw new ApiException(HttpStatus.CONFLICT, "INSUFFICIENT_STOCK",
                    "Source location does not have enough unreserved stock for this transfer.");
        }
        InventoryStockItem destination = stockItemRepository
                .findByProductVariantWarehouseForUpdate(request.catalogProductId(), variantKey,
                        request.toWarehouseId())
                .orElse(null);
        if (destination == null) {
            stockItemRepository.insertStockItemIfAbsent(
                    UUID.randomUUID(),
                    request.catalogProductId(),
                    variantKey,
                    request.toWarehouseId(),
                    source.getSku(),
                    source.getCurrency());
            destination = stockItemRepository
                    .findByProductVariantWarehouseForUpdate(request.catalogProductId(), variantKey,
                            request.toWarehouseId())
                    .orElse(null);
        }
        if (destination == null) {
            throw new ApiException(HttpStatus.CONFLICT, "STOCK_TRANSFER_FAILED",
                    "Destination stock item could not be created.");
        }

        UUID transferId = UUID.randomUUID();
        String transferReference = "TRF-" + LocalDate.now().format(REF_DATE) + "-"
                + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        int sourceAfter = source.getOnHandQuantity() - quantity;
        int destinationAfter = destination.getOnHandQuantity() + quantity;
        source.setOnHandQuantity(sourceAfter);
        stockItemRepository.save(source);
        destination.setOnHandQuantity(destinationAfter);
        stockItemRepository.save(destination);

        InventoryStockTransfer transfer = new InventoryStockTransfer();
        transfer.setId(transferId);
        transfer.setTransferReference(transferReference);
        transfer.setCatalogProductId(request.catalogProductId());
        transfer.setVariantKey(variantKey);
        transfer.setFromWarehouseId(request.fromWarehouseId());
        transfer.setToWarehouseId(request.toWarehouseId());
        transfer.setQuantity(quantity);
        transfer.setStatus("COMPLETED");
        transfer.setNote(blankToNull(request.note()));
        transfer.setActorId(actorId);
        transfer.setCreatedAt(Instant.now());
        stockTransferRepository.saveAndFlush(transfer);

        insertStockMovement(source.getId(), "TRANSFER_OUT", -quantity, 0, sourceAfter,
                source.getReservedQuantity(), "STOCK_TRANSFER", transferId,
                "Stock transferred out (" + transferReference + ").", actorId, "ADMIN");
        insertStockMovement(destination.getId(), "TRANSFER_IN", quantity, 0, destinationAfter,
                destination.getReservedQuantity(), "STOCK_TRANSFER", transferId,
                "Stock transferred in (" + transferReference + ").", actorId, "ADMIN");
        return stockMapper.toTransferResponse(transfer);
    }

    @Override
    @Transactional
    public ProductConfigResponse configureProduct(UUID catalogProductId, ProductConfigRequest request) {
        if (catalogProductId == null || request == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Product configuration is required.");
        }
        String model = request.inventoryModel() == null || request.inventoryModel().isBlank()
                ? "QUANTITY" : request.inventoryModel().trim().toUpperCase(Locale.ROOT);
        if (!INVENTORY_MODELS.contains(model)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_INVENTORY_MODEL",
                    "Inventory model must be SERIALIZED or QUANTITY.");
        }
        int threshold = request.lowStockThreshold() == null ? 0 : request.lowStockThreshold();
        if (threshold < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_LOW_STOCK_THRESHOLD",
                    "Low-stock threshold cannot be negative.");
        }
        InventoryProductConfig config = productConfigRepository.findById(catalogProductId)
                .orElseGet(() -> {
                    InventoryProductConfig created = new InventoryProductConfig();
                    created.setCatalogProductId(catalogProductId);
                    return created;
                });
        config.setInventoryModel(model);
        config.setLowStockThreshold(threshold);
        productConfigRepository.saveAndFlush(config);
        return stockMapper.toProductConfigResponse(config);
    }

    @Override
    @Transactional
    public StockItemResponse updateStockThreshold(UUID actorId, ThresholdRequest request) {
        if (request == null || request.catalogProductId() == null || request.warehouseId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Catalog product, warehouse and threshold are required.");
        }
        int threshold = request.lowStockThreshold() == null ? 0 : request.lowStockThreshold();
        if (threshold < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_LOW_STOCK_THRESHOLD",
                    "Low-stock threshold cannot be negative.");
        }
        String variantKey = normalizeVariantKey(request.variantKey());
        InventoryStockItem row = stockItemRepository
                .findByProductVariantWarehouseForUpdate(request.catalogProductId(), variantKey,
                        request.warehouseId())
                .orElse(null);
        if (row == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "STOCK_ITEM_NOT_FOUND",
                    "No stock item exists for this product, variant and location.");
        }
        row.setLowStockThreshold(threshold);
        stockItemRepository.saveAndFlush(row);
        return loadStockItemResponse(row.getId());
    }

    // ------------------------------------------------------------------ Queries

    @Override
    @Transactional(readOnly = true)
    public List<StockItemResponse> listStock(UUID catalogProductId, UUID warehouseId, UUID storeId) {
        UUID storeWarehouseId = null;
        if (storeId != null) {
            storeWarehouseId = warehouseRepository.findByStoreId(storeId)
                    .map(Warehouse::getId)
                    .orElse(null);
            if (storeWarehouseId == null) {
                return List.of();
            }
        }
        final UUID storeWarehouseFilter = storeWarehouseId;
        Specification<InventoryStockItem> specification = (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (catalogProductId != null) {
                predicates.add(cb.equal(root.get("catalogProductId"), catalogProductId));
            }
            if (warehouseId != null) {
                predicates.add(cb.equal(root.get("warehouseId"), warehouseId));
            }
            if (storeWarehouseFilter != null) {
                predicates.add(cb.equal(root.get("warehouseId"), storeWarehouseFilter));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        List<InventoryStockItem> items = stockItemRepository.findAll(specification);
        Map<UUID, Warehouse> warehouses = warehouseRepository.findAll().stream()
                .collect(Collectors.toMap(Warehouse::getId, Function.identity()));
        Map<UUID, InventoryProductConfig> configs = productConfigRepository.findAll().stream()
                .collect(Collectors.toMap(InventoryProductConfig::getCatalogProductId, Function.identity()));
        items.sort(Comparator
                .comparing(InventoryStockItem::getCatalogProductId)
                .thenComparing(InventoryStockItem::getVariantKey)
                .thenComparing(item -> {
                    Warehouse warehouse = warehouses.get(item.getWarehouseId());
                    return warehouse == null ? "" : warehouse.getCode();
                }));
        return items.stream()
                .map(item -> stockMapper.toStockItemResponse(item,
                        warehouses.get(item.getWarehouseId()),
                        configs.get(item.getCatalogProductId())))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<StockItemResponse> lowStock(UUID storeId) {
        UUID storeWarehouseId = null;
        if (storeId != null) {
            storeWarehouseId = warehouseRepository.findByStoreId(storeId)
                    .map(Warehouse::getId)
                    .orElse(null);
            if (storeWarehouseId == null) {
                return List.of();
            }
        }
        final UUID storeWarehouseFilter = storeWarehouseId;
        Specification<InventoryStockItem> specification = (root, cq, cb) -> storeWarehouseFilter == null
                ? cb.conjunction()
                : cb.equal(root.get("warehouseId"), storeWarehouseFilter);
        List<InventoryStockItem> items = stockItemRepository.findAll(specification);
        Map<UUID, Warehouse> warehouses = warehouseRepository.findAll().stream()
                .collect(Collectors.toMap(Warehouse::getId, Function.identity()));
        Map<UUID, InventoryProductConfig> configs = productConfigRepository.findAll().stream()
                .collect(Collectors.toMap(InventoryProductConfig::getCatalogProductId, Function.identity()));
        return items.stream()
                .filter(item -> {
                    InventoryProductConfig config = configs.get(item.getCatalogProductId());
                    int effective = item.getLowStockThreshold() != 0
                            ? item.getLowStockThreshold()
                            : (config == null ? 0 : config.getLowStockThreshold());
                    return effective > 0
                            && item.getOnHandQuantity() - item.getReservedQuantity() <= effective;
                })
                .sorted(Comparator
                        .comparingInt((InventoryStockItem item) ->
                                item.getOnHandQuantity() - item.getReservedQuantity())
                        .thenComparing(InventoryStockItem::getCatalogProductId))
                .map(item -> stockMapper.toStockItemResponse(item,
                        warehouses.get(item.getWarehouseId()),
                        configs.get(item.getCatalogProductId())))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ProductConfigResponse getProductConfig(UUID catalogProductId) {
        InventoryProductConfig config = productConfigRepository.findById(catalogProductId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "INVENTORY_PRODUCT_CONFIG_NOT_FOUND",
                        "No inventory configuration exists for this catalog product."));
        return stockMapper.toProductConfigResponse(config);
    }

    // ------------------------------------------------------------------ Reservation internals

    private void reserveQuantity(UUID reservationId, String reservationReference, UUID storeId,
                                 ReservationItemRequest item, int quantity) {
        String variantKey = normalizeVariantKey(item.variantKey());
        List<InventoryStockItem> rows;
        if (item.warehouseId() != null) {
            rows = stockItemRepository.lockAvailableStockRowsByWarehouse(
                    item.catalogProductId(), variantKey, item.warehouseId());
        } else if (storeId != null) {
            rows = stockItemRepository.lockAvailableStockRowsByStore(
                    item.catalogProductId(), variantKey, storeId);
        } else {
            rows = stockItemRepository.lockAvailableStockRows(item.catalogProductId(), variantKey);
        }
        int available = rows.stream()
                .mapToInt(row -> row.getOnHandQuantity() - row.getReservedQuantity())
                .sum();
        if (available < quantity) {
            throw new ApiException(HttpStatus.CONFLICT, "INSUFFICIENT_STOCK",
                    "Only " + available + " unit(s) are available for this product.");
        }
        int remaining = quantity;
        for (InventoryStockItem row : rows) {
            if (remaining == 0) {
                break;
            }
            int take = Math.min(remaining, row.getOnHandQuantity() - row.getReservedQuantity());
            if (take <= 0) {
                continue;
            }
            int reservedAfter = row.getReservedQuantity() + take;
            row.setReservedQuantity(reservedAfter);
            stockItemRepository.save(row);

            InventoryReservationItem reservationItem = new InventoryReservationItem();
            reservationItem.setId(UUID.randomUUID());
            reservationItem.setReservationId(reservationId);
            reservationItem.setLineType("QUANTITY");
            reservationItem.setCatalogProductId(item.catalogProductId());
            reservationItem.setStockItemId(row.getId());
            reservationItem.setWarehouseId(row.getWarehouseId());
            reservationItem.setQuantity(take);
            reservationItem.setCreatedAt(Instant.now());
            reservationItemRepository.save(reservationItem);

            insertStockMovement(row.getId(), "RESERVED", 0, take, row.getOnHandQuantity(), reservedAfter,
                    "RESERVATION", reservationId,
                    "Stock reserved for reservation " + reservationReference + ".",
                    null, "SYSTEM");
            remaining -= take;
        }
        if (remaining > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "INSUFFICIENT_STOCK",
                    "Only " + (quantity - remaining) + " unit(s) could be reserved.");
        }
    }

    private void reserveSerialized(UUID reservationId, String reservationReference, UUID storeId,
                                   ReservationItemRequest item, int quantity) {
        PageRequest limit = PageRequest.of(0, quantity);
        List<InventoryDevice> devices;
        if (item.warehouseId() != null) {
            devices = deviceRepository.findAvailableForReservationByWarehouse(
                    item.catalogProductId(), item.warehouseId(), limit);
        } else if (storeId != null) {
            devices = deviceRepository.findAvailableForReservationByStore(
                    item.catalogProductId(), storeId, limit);
        } else {
            devices = deviceRepository.findAvailableForReservation(item.catalogProductId(), limit);
        }
        if (devices.size() < quantity) {
            throw new ApiException(HttpStatus.CONFLICT, "INSUFFICIENT_STOCK",
                    "Only " + devices.size() + " serialized unit(s) are available for this product.");
        }
        Instant now = Instant.now();
        for (InventoryDevice device : devices) {
            device.setStatus(InventoryStatus.RESERVED);
            device.setReservedByReservationId(reservationId);
            device.setReservedAt(now);
            deviceRepository.save(device);

            InventoryReservationItem reservationItem = new InventoryReservationItem();
            reservationItem.setId(UUID.randomUUID());
            reservationItem.setReservationId(reservationId);
            reservationItem.setLineType("SERIALIZED");
            reservationItem.setCatalogProductId(item.catalogProductId());
            reservationItem.setInventoryDeviceId(device.getId());
            reservationItem.setWarehouseId(device.getWarehouseId());
            reservationItem.setQuantity(1);
            reservationItem.setCreatedAt(now);
            reservationItemRepository.save(reservationItem);

            insertDeviceMovement(device.getId(), "RESERVED", InventoryStatus.AVAILABLE,
                    InventoryStatus.RESERVED,
                    "Serialized unit reserved for reservation " + reservationReference + ".",
                    null, "SYSTEM", reservationId);
        }
    }

    private ReservationResponse releaseInternal(String reservationReference, String reason,
                                                UUID actorId, boolean expired) {
        InventoryReservation header = lockReservation(reservationReference);
        if ("RELEASED".equals(header.getStatus()) || "EXPIRED".equals(header.getStatus())) {
            return loadReservation(reservationReference);
        }
        // An expiry sweep may have selected this reference before a concurrent payment
        // committed it. Re-check the locked status so expiry never reverses a completed sale.
        if (expired && !"ACTIVE".equals(header.getStatus())) {
            return loadReservation(reservationReference);
        }
        List<InventoryReservationItem> items = loadItems(header.getId());
        boolean committed = "COMMITTED".equals(header.getStatus());
        String reasonText = reason == null || reason.isBlank() ? "Reservation released." : reason.trim();
        for (InventoryReservationItem item : items) {
            if ("QUANTITY".equals(item.getLineType())) {
                InventoryStockItem row = lockStockItem(item.getStockItemId());
                if (row == null) {
                    continue;
                }
                if (committed) {
                    int onHandAfter = row.getOnHandQuantity() + item.getQuantity();
                    row.setOnHandQuantity(onHandAfter);
                    stockItemRepository.save(row);
                    insertStockMovement(row.getId(), "RETURNED", item.getQuantity(), 0, onHandAfter,
                            row.getReservedQuantity(), "RESERVATION", header.getId(),
                            reason == null || reason.isBlank() ? "Committed reservation reversed." : reasonText,
                            actorId, actorRole(actorId));
                } else {
                    if (row.getReservedQuantity() < item.getQuantity()) {
                        throw new ApiException(HttpStatus.CONFLICT, "RESERVATION_STOCK_MISMATCH",
                                "Reserved stock no longer matches the reservation.");
                    }
                    int reservedAfter = row.getReservedQuantity() - item.getQuantity();
                    row.setReservedQuantity(reservedAfter);
                    stockItemRepository.save(row);
                    insertStockMovement(row.getId(),
                            expired ? "RESERVATION_EXPIRED" : "RESERVATION_RELEASED",
                            0, -item.getQuantity(), row.getOnHandQuantity(), reservedAfter,
                            "RESERVATION", header.getId(), reasonText,
                            actorId, actorRole(actorId));
                }
            } else {
                InventoryDevice device = deviceRepository.findByIdForUpdate(item.getInventoryDeviceId())
                        .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "RESERVATION_STOCK_MISMATCH",
                                "Reserved device could not be released."));
                String fromStatus = committed ? InventoryStatus.SOLD : InventoryStatus.RESERVED;
                boolean matches = header.getId().equals(device.getReservedByReservationId())
                        && (InventoryStatus.RESERVED.equals(device.getStatus())
                        || InventoryStatus.SOLD.equals(device.getStatus()));
                if (!matches) {
                    throw new ApiException(HttpStatus.CONFLICT, "RESERVATION_STOCK_MISMATCH",
                            "Reserved device could not be released.");
                }
                device.setStatus(InventoryStatus.AVAILABLE);
                device.setReservedByReservationId(null);
                device.setReservedAt(null);
                deviceRepository.save(device);
                insertDeviceMovement(item.getInventoryDeviceId(),
                        expired ? "RESERVATION_EXPIRED" : "RESERVATION_RELEASED",
                        fromStatus, InventoryStatus.AVAILABLE, reasonText,
                        actorId, actorRole(actorId), header.getId());
            }
        }
        header.setStatus(expired ? "EXPIRED" : "RELEASED");
        header.setReleasedAt(Instant.now());
        header.setReleaseReason(reasonText);
        reservationRepository.saveAndFlush(header);
        enqueueReservationEvent(expired ? "ReservationExpired" : "ReservationReleased", reservationReference,
                Map.of("reservationReference", reservationReference, "status", header.getStatus(), "reason", reasonText));
        return loadReservation(reservationReference);
    }

    private void enqueueReservationEvent(String eventType, String aggregateId, Map<String, Object> payload) {
        try {
            outboxService.enqueue(OutboxService.TOPIC_INVENTORY, eventType, aggregateId, payload);
        } catch (RuntimeException ignored) {
        }
    }

    private int releaseExpiredInternal() {
        List<String> expired = reservationRepository.findOverdueActiveReferences(
                Instant.now(), PageRequest.of(0, 100));
        for (String reference : expired) {
            releaseInternal(reference, "Reservation expired before payment confirmation.", null, true);
        }
        return expired.size();
    }

    private InventoryReservation lockReservation(String reference) {
        if (reference == null || reference.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Reservation reference is required.");
        }
        return reservationRepository.findByReservationReferenceForUpdate(reference.trim())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESERVATION_NOT_FOUND",
                        "Reservation was not found."));
    }

    private ReservationResponse loadReservation(String reference) {
        if (reference == null || reference.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Reservation reference is required.");
        }
        InventoryReservation reservation = reservationRepository.findByReservationReference(reference.trim())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESERVATION_NOT_FOUND",
                        "Reservation was not found."));
        return reservationMapper.toResponse(reservation, loadItems(reservation.getId()));
    }

    private List<InventoryReservationItem> loadItems(UUID reservationId) {
        return reservationItemRepository.findByReservationIdOrderByCreatedAtAscIdAsc(reservationId);
    }

    // ------------------------------------------------------------------ Stock internals

    private InventoryStockItem lockStockItem(UUID stockItemId) {
        if (stockItemId == null) {
            return null;
        }
        return stockItemRepository.findByIdForUpdate(stockItemId).orElse(null);
    }

    private StockItemResponse loadStockItemResponse(UUID stockItemId) {
        InventoryStockItem item = stockItemRepository.findById(stockItemId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "STOCK_ITEM_NOT_FOUND",
                        "Stock item was not found."));
        Warehouse warehouse = warehouseRepository.findById(item.getWarehouseId()).orElse(null);
        InventoryProductConfig config = productConfigRepository.findById(item.getCatalogProductId())
                .orElse(null);
        return stockMapper.toStockItemResponse(item, warehouse, config);
    }

    private void insertStockMovement(UUID stockItemId, String movementType, int quantityDelta,
                                     int reservedDelta, int onHandAfter, int reservedAfter,
                                     String referenceType, UUID referenceId, String reason,
                                     UUID actorId, String actorRole) {
        InventoryStockMovement movement = new InventoryStockMovement();
        movement.setId(UUID.randomUUID());
        movement.setStockItemId(stockItemId);
        movement.setMovementType(movementType);
        movement.setQuantityDelta(quantityDelta);
        movement.setReservedDelta(reservedDelta);
        movement.setOnHandAfter(onHandAfter);
        movement.setReservedAfter(reservedAfter);
        movement.setReferenceType(referenceType);
        movement.setReferenceId(referenceId);
        movement.setReason(reason);
        movement.setActorId(actorId);
        movement.setActorRole(actorRole);
        movement.setCreatedAt(Instant.now());
        stockMovementRepository.save(movement);
    }

    private void insertDeviceMovement(UUID deviceId, String movementType, String fromStatus,
                                      String toStatus, String details, UUID actorId, String actorRole,
                                      UUID referenceId) {
        InventoryMovement movement = new InventoryMovement();
        movement.setId(UUID.randomUUID());
        movement.setDeviceId(deviceId);
        movement.setMovementType(movementType);
        movement.setFromStatus(fromStatus);
        movement.setToStatus(toStatus);
        movement.setReferenceType("RESERVATION");
        movement.setReferenceId(referenceId);
        movement.setDetails(details);
        movement.setActorId(actorId);
        movement.setActorRole(actorRole);
        movement.setCreatedAt(Instant.now());
        deviceMovementRepository.save(movement);
    }

    private String productModel(UUID catalogProductId) {
        var config = productConfigRepository.findById(catalogProductId);
        if (config.isPresent()) {
            return config.get().getInventoryModel();
        }
        // Products with serialized units but no explicit configuration keep the existing
        // device workflow. Quantity products default to QUANTITY without extra setup.
        long serializedUnits = deviceRepository.countByCatalogProductIdAndStatusIn(
                catalogProductId, List.of(InventoryStatus.AVAILABLE, InventoryStatus.RESERVED));
        long quantityRows = stockItemRepository.countByCatalogProductId(catalogProductId);
        return serializedUnits > 0 && quantityRows == 0 ? "SERIALIZED" : "QUANTITY";
    }

    private void ensureQuantityProduct(UUID catalogProductId) {
        productConfigRepository.insertQuantityIfAbsent(catalogProductId);
    }

    private void requireQuantityModel(UUID catalogProductId) {
        if ("SERIALIZED".equals(productModel(catalogProductId))) {
            throw new ApiException(HttpStatus.CONFLICT, "INVENTORY_MODEL_MISMATCH",
                    "This catalog product is tracked as serialized units and cannot use quantity stock.");
        }
    }

    private UUID defaultWarehouseId() {
        return warehouseRepository.findActiveWarehousesOrdered().stream()
                .findFirst()
                .map(Warehouse::getId)
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "NO_ACTIVE_WAREHOUSE",
                        "No active warehouse is configured for inventory intake."));
    }

    private void requireActiveWarehouse(UUID warehouseId) {
        Warehouse warehouse = warehouseRepository.findById(warehouseId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "WAREHOUSE_NOT_FOUND",
                        "Active inventory location was not found."));
        if (!warehouse.isActive()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "WAREHOUSE_NOT_FOUND",
                    "Active inventory location was not found.");
        }
    }

    private String normalizeVariantKey(String variantKey) {
        if (variantKey == null || variantKey.isBlank()) {
            return "";
        }
        String normalized = variantKey.trim();
        if (normalized.length() > 64) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Variant key must be 64 characters or fewer.");
        }
        return normalized;
    }

    private String normalizeCurrency(String currency) {
        String normalized = currency == null || currency.isBlank() ? "INR"
                : currency.trim().toUpperCase(Locale.ROOT);
        if (normalized.length() != 3) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CURRENCY", "Currency must be a 3-letter code.");
        }
        return normalized;
    }

    private String actorRole(UUID actorId) {
        return actorId == null ? "SYSTEM" : "ADMIN";
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
