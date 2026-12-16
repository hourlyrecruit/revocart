package com.revocart.inventoryrefurb.service.impl;

import com.revocart.inventoryrefurb.client.CatalogInternalClient;
import com.revocart.inventoryrefurb.dto.request.AcquiredDeviceIntakeRequest;
import com.revocart.inventoryrefurb.dto.request.ApproveRequest;
import com.revocart.inventoryrefurb.dto.request.InspectionRequest;
import com.revocart.inventoryrefurb.dto.request.MoveRequest;
import com.revocart.inventoryrefurb.dto.request.QualityCheckRequest;
import com.revocart.inventoryrefurb.dto.request.RefurbishmentCompleteRequest;
import com.revocart.inventoryrefurb.dto.request.RefurbishmentStartRequest;
import com.revocart.inventoryrefurb.dto.request.ScrapRequest;
import com.revocart.inventoryrefurb.dto.request.SupplierStockItem;
import com.revocart.inventoryrefurb.dto.request.SupplierStockRequest;
import com.revocart.inventoryrefurb.dto.request.WarehouseRequest;
import com.revocart.inventoryrefurb.dto.response.DeviceDetail;
import com.revocart.inventoryrefurb.dto.response.DeviceSummary;
import com.revocart.inventoryrefurb.dto.response.InventoryStatsResponse;
import com.revocart.inventoryrefurb.dto.response.PageResponse;
import com.revocart.inventoryrefurb.dto.response.SupplierReceiptResponse;
import com.revocart.inventoryrefurb.dto.response.WarehouseResponse;
import com.revocart.inventoryrefurb.entity.InventoryDevice;
import com.revocart.inventoryrefurb.entity.InventoryMovement;
import com.revocart.inventoryrefurb.entity.InventoryProductConfig;
import com.revocart.inventoryrefurb.entity.InventoryQualityCheck;
import com.revocart.inventoryrefurb.entity.InventoryRefurbishmentTask;
import com.revocart.inventoryrefurb.entity.InventoryStockItem;
import com.revocart.inventoryrefurb.entity.SupplierStockReceipt;
import com.revocart.inventoryrefurb.entity.Warehouse;
import com.revocart.inventoryrefurb.exception.ApiException;
import com.revocart.inventoryrefurb.mapper.DeviceMapper;
import com.revocart.inventoryrefurb.mapper.WarehouseMapper;
import com.revocart.inventoryrefurb.repository.InventoryDeviceRepository;
import com.revocart.inventoryrefurb.repository.InventoryMovementRepository;
import com.revocart.inventoryrefurb.repository.InventoryProductConfigRepository;
import com.revocart.inventoryrefurb.repository.InventoryQualityCheckRepository;
import com.revocart.inventoryrefurb.repository.InventoryRefurbishmentTaskRepository;
import com.revocart.inventoryrefurb.repository.InventoryStockItemRepository;
import com.revocart.inventoryrefurb.repository.SupplierStockReceiptRepository;
import com.revocart.inventoryrefurb.repository.WarehouseRepository;
import com.revocart.inventoryrefurb.service.InventoryService;
import com.revocart.inventoryrefurb.service.InventoryStatus;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class InventoryServiceImpl implements InventoryService {

    private static final Set<String> SOURCE_TYPES = Set.of("SUPPLIER_STOCK", "CUSTOMER_ACQUISITION");
    private static final Set<String> GRADES = Set.of("NEW", "USED", "GRADE_A", "GRADE_B", "GRADE_C", "SCRAP");
    private static final Pattern IMEI_PATTERN = Pattern.compile("\\d{15}");
    private static final DateTimeFormatter REF_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final WarehouseRepository warehouseRepository;
    private final SupplierStockReceiptRepository receiptRepository;
    private final InventoryDeviceRepository deviceRepository;
    private final InventoryQualityCheckRepository qualityCheckRepository;
    private final InventoryRefurbishmentTaskRepository refurbishmentTaskRepository;
    private final InventoryMovementRepository movementRepository;
    private final InventoryStockItemRepository stockItemRepository;
    private final InventoryProductConfigRepository productConfigRepository;
    private final CatalogInternalClient catalogClient;
    private final WarehouseMapper warehouseMapper;
    private final DeviceMapper deviceMapper;

    public InventoryServiceImpl(WarehouseRepository warehouseRepository,
                                SupplierStockReceiptRepository receiptRepository,
                                InventoryDeviceRepository deviceRepository,
                                InventoryQualityCheckRepository qualityCheckRepository,
                                InventoryRefurbishmentTaskRepository refurbishmentTaskRepository,
                                InventoryMovementRepository movementRepository,
                                InventoryStockItemRepository stockItemRepository,
                                InventoryProductConfigRepository productConfigRepository,
                                CatalogInternalClient catalogClient,
                                WarehouseMapper warehouseMapper,
                                DeviceMapper deviceMapper) {
        this.warehouseRepository = warehouseRepository;
        this.receiptRepository = receiptRepository;
        this.deviceRepository = deviceRepository;
        this.qualityCheckRepository = qualityCheckRepository;
        this.refurbishmentTaskRepository = refurbishmentTaskRepository;
        this.movementRepository = movementRepository;
        this.stockItemRepository = stockItemRepository;
        this.productConfigRepository = productConfigRepository;
        this.catalogClient = catalogClient;
        this.warehouseMapper = warehouseMapper;
        this.deviceMapper = deviceMapper;
    }

    // ------------------------------------------------------------------ Queries

    @Override
    @Transactional(readOnly = true)
    public PageResponse<DeviceSummary> listDevices(String status, String sourceType, String conditionGrade,
                                                   UUID warehouseId, UUID catalogProductId, String query,
                                                   int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 100));
        int safePage = Math.max(0, page);

        String normalizedStatus = null;
        if (status != null && !status.isBlank()) {
            normalizedStatus = status.trim().toUpperCase(Locale.ROOT);
            if (!InventoryStatus.ALL.contains(normalizedStatus)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_STATUS_FILTER", "Unknown inventory status.");
            }
        }
        String normalizedSource = null;
        if (sourceType != null && !sourceType.isBlank()) {
            normalizedSource = sourceType.trim().toUpperCase(Locale.ROOT);
            if (!SOURCE_TYPES.contains(normalizedSource)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SOURCE_FILTER", "Unknown inventory source type.");
            }
        }
        String normalizedGrade = null;
        if (conditionGrade != null && !conditionGrade.isBlank()) {
            normalizedGrade = conditionGrade.trim().toUpperCase(Locale.ROOT);
            if (!GRADES.contains(normalizedGrade)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CONDITION_FILTER", "Unknown condition grade.");
            }
        }

        final String statusFilter = normalizedStatus;
        final String sourceFilter = normalizedSource;
        final String gradeFilter = normalizedGrade;
        final String textFilter = query == null || query.isBlank() ? null : query.trim().toLowerCase(Locale.ROOT);

        Specification<InventoryDevice> specification = (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (statusFilter != null) {
                predicates.add(cb.equal(root.get("status"), statusFilter));
            }
            if (sourceFilter != null) {
                predicates.add(cb.equal(root.get("sourceType"), sourceFilter));
            }
            if (gradeFilter != null) {
                predicates.add(cb.equal(root.get("conditionGrade"), gradeFilter));
            }
            if (warehouseId != null) {
                predicates.add(cb.equal(root.get("warehouseId"), warehouseId));
            }
            if (catalogProductId != null) {
                predicates.add(cb.equal(root.get("catalogProductId"), catalogProductId));
            }
            if (textFilter != null) {
                String like = "%" + textFilter + "%";
                Expression<String> unitCode = cb.lower(root.get("unitCode"));
                Expression<String> brand = cb.lower(root.get("brand"));
                Expression<String> model = cb.lower(root.get("model"));
                Expression<String> imei = cb.lower(cb.coalesce(root.<String>get("imei"), ""));
                Expression<String> serial = cb.lower(cb.coalesce(root.<String>get("serialNumber"), ""));
                Expression<String> sellingRef = cb.lower(cb.coalesce(root.<String>get("sellingRequestReference"), ""));
                predicates.add(cb.or(
                        cb.like(unitCode, like),
                        cb.like(brand, like),
                        cb.like(model, like),
                        cb.like(imei, like),
                        cb.like(serial, like),
                        cb.like(sellingRef, like)
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        PageRequest pageable = PageRequest.of(safePage, safeSize,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("unitCode")));
        Page<InventoryDevice> result = deviceRepository.findAll(specification, pageable);
        Map<UUID, Warehouse> warehouses = warehouseRepository.findAll().stream()
                .collect(Collectors.toMap(Warehouse::getId, Function.identity()));
        List<DeviceSummary> content = result.getContent().stream()
                .map(device -> deviceMapper.toSummary(device, warehouses.get(device.getWarehouseId())))
                .toList();
        return new PageResponse<>(
                content,
                safePage,
                safeSize,
                result.getTotalElements(),
                result.getTotalPages(),
                result.isFirst(),
                result.isLast()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public DeviceDetail getDevice(UUID id) {
        InventoryDevice device = deviceRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "INVENTORY_DEVICE_NOT_FOUND",
                        "Inventory device was not found."));
        return buildDetail(device);
    }

    @Override
    @Transactional(readOnly = true)
    public DeviceDetail getBySellingRequestIdInternal(UUID sellingRequestId) {
        InventoryDevice device = deviceRepository.findBySellingRequestId(sellingRequestId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "INVENTORY_DEVICE_NOT_FOUND",
                        "No inventory device exists for this selling request."));
        return getDevice(device.getId());
    }

    @Override
    @Transactional(readOnly = true)
    public List<WarehouseResponse> listWarehouses() {
        return warehouseRepository.findAllByOrderByCodeAsc().stream()
                .map(warehouseMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public InventoryStatsResponse stats() {
        long total = deviceRepository.count();
        long available = deviceRepository.countByStatus(InventoryStatus.AVAILABLE);
        long intakePending = deviceRepository.countByStatus(InventoryStatus.INTAKE_PENDING);
        long refurbishment = deviceRepository.countByStatusIn(
                List.of(InventoryStatus.REFURBISHMENT_REQUIRED, InventoryStatus.REFURB_IN_PROGRESS));
        long qualityApproval = deviceRepository.countByStatus(InventoryStatus.QUALITY_APPROVAL);
        long reserved = deviceRepository.countByStatus(InventoryStatus.RESERVED);
        long sold = deviceRepository.countByStatus(InventoryStatus.SOLD);
        long scrapped = deviceRepository.countByStatus(InventoryStatus.SCRAPPED);
        long supplier = deviceRepository.countBySourceType("SUPPLIER_STOCK");
        long acquired = deviceRepository.countBySourceType("CUSTOMER_ACQUISITION");
        BigDecimal availableCost = deviceRepository.sumAcquisitionCostByStatus(InventoryStatus.AVAILABLE);
        BigDecimal acquiredCost = deviceRepository.sumAcquisitionCostBySourceTypeAndStatusNot(
                "CUSTOMER_ACQUISITION", InventoryStatus.SCRAPPED);
        long quantityOnHand = stockItemRepository.sumOnHandQuantity();
        long quantityReserved = stockItemRepository.sumReservedQuantity();
        long lowStockItems = countLowStockItems();

        Map<String, Long> byStatus = new LinkedHashMap<>();
        for (String status : List.of("INTAKE_PENDING", "REFURBISHMENT_REQUIRED", "REFURB_IN_PROGRESS",
                "QUALITY_APPROVAL", "AVAILABLE", "RESERVED", "SOLD", "SCRAPPED")) {
            byStatus.put(status, deviceRepository.countByStatus(status));
        }
        return new InventoryStatsResponse(
                total,
                available,
                intakePending,
                refurbishment,
                qualityApproval,
                reserved,
                sold,
                scrapped,
                supplier,
                acquired,
                availableCost == null ? BigDecimal.ZERO : availableCost,
                acquiredCost == null ? BigDecimal.ZERO : acquiredCost,
                quantityOnHand,
                quantityReserved,
                Math.max(0, quantityOnHand - quantityReserved),
                lowStockItems,
                byStatus
        );
    }

    private long countLowStockItems() {
        List<InventoryStockItem> items = stockItemRepository.findAll();
        Map<UUID, InventoryProductConfig> configs = productConfigRepository.findAll().stream()
                .collect(Collectors.toMap(InventoryProductConfig::getCatalogProductId, Function.identity()));
        return items.stream().filter(item -> {
            InventoryProductConfig config = configs.get(item.getCatalogProductId());
            int effective = item.getLowStockThreshold() != 0
                    ? item.getLowStockThreshold()
                    : (config == null ? 0 : config.getLowStockThreshold());
            return effective > 0 && item.getOnHandQuantity() - item.getReservedQuantity() <= effective;
        }).count();
    }

    // ------------------------------------------------------------------ Commands

    @Override
    @Transactional
    public WarehouseResponse createWarehouse(WarehouseRequest request) {
        String code = required(request == null ? null : request.code(), "Warehouse code is required.")
                .toUpperCase(Locale.ROOT);
        String name = required(request.name(), "Warehouse name is required.");
        if (code.length() > 32 || name.length() > 120) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Warehouse code or name is too long.");
        }
        String locationType = request.locationType() == null || request.locationType().isBlank()
                ? "WAREHOUSE" : request.locationType().trim().toUpperCase(Locale.ROOT);
        if (!Set.of("WAREHOUSE", "STORE").contains(locationType)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_LOCATION_TYPE",
                    "Location type must be WAREHOUSE or STORE.");
        }
        if ("WAREHOUSE".equals(locationType) && request.storeId() != null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "STORE_REFERENCE_NOT_ALLOWED",
                    "A warehouse cannot be mapped to a store id.");
        }
        if (warehouseRepository.existsByCode(code)
                || (request.storeId() != null && warehouseRepository.existsByStoreId(request.storeId()))) {
            throw new ApiException(HttpStatus.CONFLICT, "WAREHOUSE_CODE_EXISTS",
                    "A warehouse or store location with this code or store mapping already exists.");
        }
        Warehouse warehouse = new Warehouse();
        warehouse.setId(UUID.randomUUID());
        warehouse.setCode(code);
        warehouse.setName(name);
        warehouse.setAddress(blankToNull(request.address()));
        warehouse.setActive(true);
        warehouse.setLocationType(locationType);
        warehouse.setStoreId(request.storeId());
        try {
            warehouseRepository.saveAndFlush(warehouse);
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(HttpStatus.CONFLICT, "WAREHOUSE_CODE_EXISTS",
                    "A warehouse or store location with this code or store mapping already exists.");
        }
        return warehouseMapper.toResponse(warehouse);
    }

    @Override
    @Transactional
    public WarehouseResponse mapStoreLocation(UUID warehouseId, UUID storeId) {
        Warehouse warehouse = warehouseRepository.findById(warehouseId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "WAREHOUSE_NOT_FOUND",
                        "Warehouse was not found."));
        if (!"STORE".equals(warehouse.getLocationType())) {
            throw new ApiException(HttpStatus.CONFLICT, "LOCATION_NOT_A_STORE",
                    "Only STORE inventory locations can be mapped to a store.");
        }
        if (storeId == null) {
            // A null store id clears the mapping so the location can be reassigned later.
            warehouse.setStoreId(null);
            warehouseRepository.saveAndFlush(warehouse);
            return warehouseMapper.toResponse(warehouse);
        }
        warehouseRepository.findByStoreId(storeId).ifPresent(existing -> {
            if (!existing.getId().equals(warehouseId)) {
                throw new ApiException(HttpStatus.CONFLICT, "STORE_ALREADY_MAPPED",
                        "This store is already mapped to another inventory location.");
            }
        });
        warehouse.setStoreId(storeId);
        try {
            warehouseRepository.saveAndFlush(warehouse);
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(HttpStatus.CONFLICT, "STORE_ALREADY_MAPPED",
                    "This store is already mapped to another inventory location.");
        }
        return warehouseMapper.toResponse(warehouse);
    }

    @Override
    @Transactional(readOnly = true)
    public WarehouseResponse getWarehouse(UUID id) {
        return warehouseRepository.findById(id)
                .map(warehouseMapper::toResponse)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "WAREHOUSE_NOT_FOUND",
                        "Warehouse was not found."));
    }

    @Override
    @Transactional
    public SupplierReceiptResponse createSupplierStock(UUID actorId, SupplierStockRequest request) {
        if (request == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Supplier stock request is required.");
        }
        String supplierName = required(request.supplierName(), "Supplier name is required.");
        if (supplierName.length() > 160) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Supplier name is too long.");
        }
        if (request.items() == null || request.items().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "At least one supplier stock item is required.");
        }
        UUID warehouseId = request.warehouseId() == null ? defaultWarehouseId() : request.warehouseId();
        requireActiveWarehouse(warehouseId);

        int totalUnits = 0;
        List<PreparedUnit> prepared = new ArrayList<>();
        for (SupplierStockItem item : request.items()) {
            if (item == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Stock item cannot be null.");
            }
            String brand = required(item.brand(), "Brand is required for every stock item.");
            String model = required(item.model(), "Model is required for every stock item.");
            String category = required(item.deviceCategory(), "Device category is required for every stock item.");
            int quantity = item.quantity() == null ? 1 : item.quantity();
            if (quantity < 1 || quantity > 500) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_QUANTITY",
                        "Quantity must be between 1 and 500 for each stock item.");
            }
            String grade = item.conditionGrade() == null || item.conditionGrade().isBlank()
                    ? "NEW" : item.conditionGrade().trim().toUpperCase(Locale.ROOT);
            if (!GRADES.contains(grade) || "USED".equals(grade) || "SCRAP".equals(grade)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CONDITION_GRADE",
                        "Supplier stock condition grade must be NEW, GRADE_A, GRADE_B, or GRADE_C.");
            }
            List<String> serials = normalizeOptionalList(item.serialNumbers(), quantity, "serialNumbers");
            List<String> imeis = normalizeOptionalList(item.imeiNumbers(), quantity, "imeiNumbers");
            BigDecimal unitCost = item.unitCost() == null ? BigDecimal.ZERO : item.unitCost();
            if (unitCost.compareTo(BigDecimal.ZERO) < 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_COST", "Unit cost cannot be negative.");
            }
            String currency = normalizeCurrency(item.currency());
            for (int i = 0; i < quantity; i++) {
                String imei = imeis == null ? null : blankToNull(imeis.get(i));
                String serial = serials == null ? null : blankToNull(serials.get(i));
                if (imei != null && !imei.matches("\\d{15}")) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_IMEI", "IMEI must be 15 digits.");
                }
                prepared.add(new PreparedUnit(item.catalogProductId(), blankToNull(item.sku()), category, brand, model,
                        blankToNull(item.variant()), blankToNull(item.storage()), item.purchaseYear(), imei, serial,
                        unitCost, currency, grade));
                totalUnits++;
            }
        }

        UUID receiptId = UUID.randomUUID();
        String receiptReference = "SUP-" + LocalDate.now().format(REF_DATE) + "-"
                + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        SupplierStockReceipt receipt = new SupplierStockReceipt();
        receipt.setId(receiptId);
        receipt.setReceiptReference(receiptReference);
        receipt.setSupplierName(supplierName);
        receipt.setSupplierInvoiceReference(blankToNull(request.invoiceReference()));
        receipt.setWarehouseId(warehouseId);
        receipt.setReceivedBy(actorId);
        receipt.setNotes(blankToNull(request.notes()));
        receipt.setTotalUnits(totalUnits);
        receiptRepository.saveAndFlush(receipt);

        List<UUID> deviceIds = new ArrayList<>();
        for (PreparedUnit unit : prepared) {
            if (unit.imei() != null && deviceRepository.existsByImeiIgnoreCase(unit.imei())) {
                throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_DEVICE_IDENTIFIER",
                        "An inventory device with this IMEI or serial number already exists.");
            }
            if (unit.serialNumber() != null && deviceRepository.existsBySerialNumberIgnoreCase(unit.serialNumber())) {
                throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_DEVICE_IDENTIFIER",
                        "An inventory device with this IMEI or serial number already exists.");
            }
            InventoryDevice device = new InventoryDevice();
            device.setId(UUID.randomUUID());
            device.setUnitCode(nextUnitCode());
            device.setSourceType("SUPPLIER_STOCK");
            device.setSupplierReceiptId(receiptId);
            device.setCatalogProductId(unit.catalogProductId());
            device.setSku(unit.sku());
            device.setDeviceCategory(unit.deviceCategory());
            device.setBrand(unit.brand());
            device.setModel(unit.model());
            device.setVariant(unit.variant());
            device.setStorage(unit.storage());
            device.setPurchaseYear(unit.purchaseYear());
            device.setImei(unit.imei());
            device.setSerialNumber(unit.serialNumber());
            device.setAcquisitionCost(unit.unitCost());
            device.setCurrency(unit.currency());
            device.setConditionGrade(unit.conditionGrade());
            device.setQualityStatus("PENDING");
            device.setRefurbishmentStatus("NOT_REQUIRED");
            device.setStatus(InventoryStatus.INTAKE_PENDING);
            device.setWarehouseId(warehouseId);
            device.setNotes(blankToNull(request.notes()));
            device.setCreatedBy(actorId);
            device.setUpdatedBy(actorId);
            try {
                deviceRepository.saveAndFlush(device);
            } catch (DataIntegrityViolationException ex) {
                throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_DEVICE_IDENTIFIER",
                        "An inventory device with this IMEI or serial number already exists.");
            }
            insertMovement(device.getId(), "RECEIVED", null, InventoryStatus.INTAKE_PENDING,
                    null, warehouseId, "SUPPLIER_RECEIPT", receiptId,
                    "Supplier stock received from " + supplierName + " (" + receiptReference + ").",
                    actorId, "ADMIN");
            deviceIds.add(device.getId());
        }
        return new SupplierReceiptResponse(receiptId, receiptReference, supplierName,
                blankToNull(request.invoiceReference()), warehouseId, totalUnits, deviceIds,
                receipt.getCreatedAt() == null ? Instant.now() : receipt.getCreatedAt());
    }

    @Override
    @Transactional
    public DeviceDetail intakeAcquiredDeviceInternal(AcquiredDeviceIntakeRequest request) {
        if (request == null || request.sellingRequestId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "sellingRequestId is required for acquired device intake.");
        }
        var existing = deviceRepository.findBySellingRequestId(request.sellingRequestId());
        if (existing.isPresent()) {
            // Idempotent retry from operations: return the already-created intake record.
            return getDevice(existing.get().getId());
        }
        String brand = required(request.brand(), "Brand is required for acquired device intake.");
        String model = required(request.model(), "Model is required for acquired device intake.");
        String category = request.deviceCategory() == null || request.deviceCategory().isBlank()
                ? "Mobile" : request.deviceCategory().trim();
        BigDecimal cost = request.acquisitionCost() == null ? BigDecimal.ZERO : request.acquisitionCost();
        if (cost.compareTo(BigDecimal.ZERO) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_COST", "Acquisition cost cannot be negative.");
        }
        UUID warehouseId = defaultWarehouseId();
        String externalIdentifier = blankToNull(request.imeiSerial());
        String imei = null;
        String serial = null;
        if (externalIdentifier != null) {
            if (IMEI_PATTERN.matcher(externalIdentifier).matches()) {
                imei = externalIdentifier;
            } else {
                serial = externalIdentifier;
            }
        }
        if ((imei != null && deviceRepository.existsByImeiIgnoreCase(imei))
                || (serial != null && deviceRepository.existsBySerialNumberIgnoreCase(serial))) {
            throw new ApiException(HttpStatus.CONFLICT, "INVENTORY_INTAKE_CONFLICT",
                    "An inventory device with this selling request, IMEI, or serial number already exists.");
        }
        InventoryDevice device = new InventoryDevice();
        device.setId(UUID.randomUUID());
        device.setUnitCode(nextUnitCode());
        device.setSourceType("CUSTOMER_ACQUISITION");
        device.setSellingRequestId(request.sellingRequestId());
        device.setSellingRequestReference(blankToNull(request.sellingRequestReference()));
        device.setCustomerId(request.customerId());
        device.setCustomerName(blankToNull(request.customerName()));
        device.setCustomerPhone(blankToNull(request.customerPhone()));
        device.setCustomerCity(blankToNull(request.city()));
        device.setCustomerState(blankToNull(request.state()));
        device.setDeviceCategory(category);
        device.setBrand(brand);
        device.setModel(model);
        device.setVariant(blankToNull(request.variant()));
        device.setStorage(blankToNull(request.storage()));
        device.setPurchaseYear(request.purchaseYear());
        device.setImei(imei);
        device.setSerialNumber(serial);
        device.setAcquisitionCost(cost);
        device.setCurrency(normalizeCurrency(request.currency()));
        device.setConditionGrade("USED");
        device.setInspectionResult(blankToNull(request.inspectionResult()));
        device.setInspectionFindings(blankToNull(request.conditionNotes()));
        device.setInspectionTests(request.inspectionTests());
        device.setConditionChecklist(request.conditionChecklist() == null
                ? new LinkedHashMap<>() : new LinkedHashMap<>(request.conditionChecklist()));
        device.setQualityStatus("PENDING");
        device.setRefurbishmentStatus("NOT_REQUIRED");
        device.setStatus(InventoryStatus.INTAKE_PENDING);
        device.setWarehouseId(warehouseId);
        try {
            deviceRepository.saveAndFlush(device);
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(HttpStatus.CONFLICT, "INVENTORY_INTAKE_CONFLICT",
                    "An inventory device with this selling request, IMEI, or serial number already exists.");
        }
        insertMovement(device.getId(), "RECEIVED", null, InventoryStatus.INTAKE_PENDING,
                null, warehouseId, "SELLING_REQUEST", request.sellingRequestId(),
                "Acquired used device received from customer selling request "
                        + (request.sellingRequestReference() == null ? "" : request.sellingRequestReference()) + ".",
                null, "SYSTEM");
        return getDevice(device.getId());
    }

    @Override
    @Transactional
    public DeviceDetail inspectDevice(UUID actorId, UUID deviceId, InspectionRequest request) {
        InventoryDevice device = lockDevice(deviceId);
        String fromStatus = device.getStatus();
        requireStatus(fromStatus, Set.of(InventoryStatus.INTAKE_PENDING),
                "Inspection can only be recorded while the device is INTAKE_PENDING.");
        String inspectionResult = required(request == null ? null : request.inspectionResult(),
                "Inspection result is required.");
        String grade = request.conditionGrade() == null || request.conditionGrade().isBlank()
                ? device.getConditionGrade() : request.conditionGrade().trim().toUpperCase(Locale.ROOT);
        if (!GRADES.contains(grade)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CONDITION_GRADE", "Unknown condition grade.");
        }
        boolean requiresRefurbishment = Boolean.TRUE.equals(request.requiresRefurbishment());
        String targetStatus;
        String refurbishmentStatus;
        if ("SCRAP".equals(grade)) {
            targetStatus = InventoryStatus.SCRAPPED;
            refurbishmentStatus = "NOT_REQUIRED";
        } else if (requiresRefurbishment) {
            targetStatus = InventoryStatus.REFURBISHMENT_REQUIRED;
            refurbishmentStatus = "REQUIRED";
        } else {
            targetStatus = InventoryStatus.QUALITY_APPROVAL;
            refurbishmentStatus = "NOT_REQUIRED";
        }
        device.setInspectionResult(inspectionResult);
        device.setInspectionFindings(blankToNull(request.inspectionFindings()));
        device.setConditionGrade(grade);
        device.setRefurbishmentStatus(refurbishmentStatus);
        device.setStatus(targetStatus);
        device.setUpdatedBy(actorId);
        deviceRepository.save(device);
        insertMovement(deviceId, "INSPECTION_RECORDED", fromStatus, targetStatus,
                null, null, "INVENTORY_DEVICE", deviceId,
                "Inspection result=" + inspectionResult + ", grade=" + grade
                        + ", requiresRefurbishment=" + requiresRefurbishment,
                actorId, "ADMIN");
        return getDevice(deviceId);
    }

    @Override
    @Transactional
    public DeviceDetail recordQualityCheck(UUID actorId, UUID deviceId, QualityCheckRequest request) {
        InventoryDevice device = lockDevice(deviceId);
        String currentStatus = device.getStatus();
        if (!Set.of(InventoryStatus.QUALITY_APPROVAL, InventoryStatus.REFURB_IN_PROGRESS,
                InventoryStatus.REFURBISHMENT_REQUIRED).contains(currentStatus)) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATUS_TRANSITION",
                    "Quality checks can only be recorded during quality approval or refurbishment.");
        }
        String checkType = required(request == null ? null : request.checkType(), "Check type is required.");
        String result = required(request.result(), "Quality check result is required.").toUpperCase(Locale.ROOT);
        if (!Set.of("PASS", "FAIL").contains(result)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_QUALITY_RESULT",
                    "Quality check result must be PASS or FAIL.");
        }
        InventoryQualityCheck check = new InventoryQualityCheck();
        check.setId(UUID.randomUUID());
        check.setDeviceId(deviceId);
        check.setCheckType(checkType);
        check.setResult(result);
        check.setNotes(blankToNull(request.notes()));
        check.setCheckedBy(actorId);
        check.setCheckedAt(Instant.now());
        qualityCheckRepository.saveAndFlush(check);
        String aggregate = recomputeQualityStatus(deviceId);
        device.setQualityStatus(aggregate);
        deviceRepository.save(device);
        insertMovement(deviceId, "QUALITY_CHECK_RECORDED", currentStatus, currentStatus,
                null, null, "QUALITY_CHECK", check.getId(),
                "Check=" + checkType + ", result=" + result + ", aggregate=" + aggregate,
                actorId, "ADMIN");
        return getDevice(deviceId);
    }

    @Override
    @Transactional
    public DeviceDetail startRefurbishment(UUID actorId, UUID deviceId, RefurbishmentStartRequest request) {
        InventoryDevice device = lockDevice(deviceId);
        String fromStatus = device.getStatus();
        boolean allowed = InventoryStatus.REFURBISHMENT_REQUIRED.equals(fromStatus)
                || (InventoryStatus.QUALITY_APPROVAL.equals(fromStatus)
                && "FAILED".equals(device.getQualityStatus()));
        if (!allowed) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATUS_TRANSITION",
                    "Refurbishment can only start when required or after a failed quality check.");
        }
        String taskType = required(request == null ? null : request.taskType(),
                "Refurbishment task type is required.");
        InventoryRefurbishmentTask task = new InventoryRefurbishmentTask();
        task.setId(UUID.randomUUID());
        task.setDeviceId(deviceId);
        task.setTaskType(taskType);
        task.setStatus("IN_PROGRESS");
        task.setAssignedTo(request.assignedTo());
        task.setNotes(blankToNull(request.notes()));
        task.setCreatedBy(actorId);
        task.setStartedAt(Instant.now());
        refurbishmentTaskRepository.saveAndFlush(task);
        device.setStatus(InventoryStatus.REFURB_IN_PROGRESS);
        device.setRefurbishmentStatus("IN_PROGRESS");
        device.setUpdatedBy(actorId);
        deviceRepository.save(device);
        insertMovement(deviceId, "REFURBISHMENT_STARTED", fromStatus, InventoryStatus.REFURB_IN_PROGRESS,
                null, null, "REFURBISHMENT_TASK", task.getId(),
                "Refurbishment task started: " + taskType, actorId, "ADMIN");
        return getDevice(deviceId);
    }

    @Override
    @Transactional
    public DeviceDetail completeRefurbishment(UUID actorId, UUID deviceId,
                                              RefurbishmentCompleteRequest request) {
        InventoryDevice device = lockDevice(deviceId);
        String fromStatus = device.getStatus();
        requireStatus(fromStatus, Set.of(InventoryStatus.REFURB_IN_PROGRESS),
                "Refurbishment can only be completed while the device is REFURB_IN_PROGRESS.");
        List<InventoryRefurbishmentTask> tasks = refurbishmentTaskRepository.findInProgressForDevice(deviceId);
        if (tasks.isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "NO_ACTIVE_REFURBISHMENT_TASK",
                    "No in-progress refurbishment task exists for this device.");
        }
        String notes = request == null ? null : blankToNull(request.notes());
        Instant now = Instant.now();
        for (InventoryRefurbishmentTask task : tasks) {
            task.setStatus("COMPLETED");
            task.setCompletedAt(now);
            task.setCompletedBy(actorId);
            if (notes != null) {
                task.setNotes(notes);
            }
            refurbishmentTaskRepository.save(task);
        }
        device.setStatus(InventoryStatus.QUALITY_APPROVAL);
        device.setRefurbishmentStatus("COMPLETED");
        device.setUpdatedBy(actorId);
        deviceRepository.save(device);
        insertMovement(deviceId, "REFURBISHMENT_COMPLETED", fromStatus, InventoryStatus.QUALITY_APPROVAL,
                null, null, "INVENTORY_DEVICE", deviceId,
                "Refurbishment completed; device returned to quality approval.", actorId, "ADMIN");
        return getDevice(deviceId);
    }

    @Override
    @Transactional
    public DeviceDetail approveForAvailability(UUID actorId, UUID deviceId, ApproveRequest request) {
        InventoryDevice device = lockDevice(deviceId);
        String fromStatus = device.getStatus();
        requireStatus(fromStatus, Set.of(InventoryStatus.QUALITY_APPROVAL),
                "Only devices in QUALITY_APPROVAL can be approved for availability.");
        if (!"PASSED".equals(device.getQualityStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "QUALITY_CHECK_REQUIRED",
                    "All recorded quality checks must pass before the device can be approved.");
        }
        if (!Set.of("COMPLETED", "NOT_REQUIRED").contains(device.getRefurbishmentStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "REFURBISHMENT_INCOMPLETE",
                    "Required refurbishment must be completed before the device can be approved.");
        }
        UUID catalogProductId = request != null && request.catalogProductId() != null
                ? request.catalogProductId() : device.getCatalogProductId();
        if (catalogProductId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CATALOG_PRODUCT_REQUIRED",
                    "A catalog product must be linked before the device can be made available.");
        }
        String sku = request != null && request.sku() != null && !request.sku().isBlank()
                ? request.sku().trim() : device.getSku();
        Map<String, Object> product = catalogClient.getProduct(catalogProductId);
        Object productType = product == null ? null : product.get("productType");
        if (productType != null && "USED".equalsIgnoreCase(String.valueOf(productType))) {
            throw new ApiException(HttpStatus.CONFLICT, "USED_NOT_CUSTOMER_SELLABLE",
                    "Used devices cannot be offered as catalog products until approved/refurbished.");
        }
        device.setCatalogProductId(catalogProductId);
        device.setSku(sku);
        device.setStatus(InventoryStatus.AVAILABLE);
        device.setUpdatedBy(actorId);
        deviceRepository.save(device);
        insertMovement(deviceId, "AVAILABILITY_APPROVED", fromStatus, InventoryStatus.AVAILABLE,
                null, null, "CATALOG_PRODUCT", catalogProductId,
                "Device approved for availability against catalog product " + catalogProductId
                        + ". M04 is the stock authority; no catalog stock counter is updated.",
                actorId, "ADMIN");
        return getDevice(deviceId);
    }

    @Override
    @Transactional
    public DeviceDetail scrapDevice(UUID actorId, UUID deviceId, ScrapRequest request) {
        InventoryDevice device = lockDevice(deviceId);
        String fromStatus = device.getStatus();
        if (InventoryStatus.SCRAPPED.equals(fromStatus)) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATUS_TRANSITION", "Device is already scrapped.");
        }
        if (InventoryStatus.RESERVED.equals(fromStatus) || InventoryStatus.SOLD.equals(fromStatus)) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATUS_TRANSITION",
                    "Reserved or sold devices cannot be scrapped.");
        }
        String reason = request == null ? null : blankToNull(request.reason());
        if (reason == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "A scrap reason is required.");
        }
        device.setStatus(InventoryStatus.SCRAPPED);
        device.setConditionGrade("SCRAP");
        device.setNotes(reason);
        device.setUpdatedBy(actorId);
        deviceRepository.save(device);
        insertMovement(deviceId, "DEVICE_SCRAPPED", fromStatus, InventoryStatus.SCRAPPED,
                null, null, "INVENTORY_DEVICE", deviceId,
                "Device scrapped. Reason: " + reason, actorId, "ADMIN");
        return getDevice(deviceId);
    }

    @Override
    @Transactional
    public DeviceDetail moveDevice(UUID actorId, UUID deviceId, MoveRequest request) {
        InventoryDevice device = lockDevice(deviceId);
        String currentStatus = device.getStatus();
        if (InventoryStatus.SCRAPPED.equals(currentStatus)) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATUS_TRANSITION",
                    "Scrapped devices cannot be moved.");
        }
        if (InventoryStatus.RESERVED.equals(currentStatus) || InventoryStatus.SOLD.equals(currentStatus)) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATUS_TRANSITION",
                    "Reserved or sold devices cannot be moved.");
        }
        if (request == null || request.warehouseId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Target warehouse is required.");
        }
        requireActiveWarehouse(request.warehouseId());
        UUID fromWarehouseId = device.getWarehouseId();
        if (request.warehouseId().equals(fromWarehouseId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "SAME_WAREHOUSE",
                    "Device is already stored in the requested warehouse.");
        }
        device.setWarehouseId(request.warehouseId());
        device.setUpdatedBy(actorId);
        deviceRepository.save(device);
        String note = blankToNull(request.note());
        insertMovement(deviceId, "LOCATION_CHANGED", currentStatus, currentStatus,
                fromWarehouseId, request.warehouseId(), "INVENTORY_DEVICE", deviceId,
                note == null ? "Device moved to another warehouse." : note,
                actorId, "ADMIN");
        return getDevice(deviceId);
    }

    // ------------------------------------------------------------------ Helpers

    private DeviceDetail buildDetail(InventoryDevice device) {
        Warehouse warehouse = warehouseRepository.findById(device.getWarehouseId()).orElse(null);
        List<InventoryQualityCheck> checks =
                qualityCheckRepository.findByDeviceIdOrderByCheckedAtAscIdAsc(device.getId());
        List<InventoryRefurbishmentTask> tasks =
                refurbishmentTaskRepository.findByDeviceIdOrderByStartedAtAscIdAsc(device.getId());
        List<InventoryMovement> movements =
                movementRepository.findByDeviceIdOrderByCreatedAtAscIdAsc(device.getId());
        return deviceMapper.toDetail(device, warehouse, checks, tasks, movements);
    }

    private InventoryDevice lockDevice(UUID id) {
        return deviceRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "INVENTORY_DEVICE_NOT_FOUND",
                        "Inventory device was not found."));
    }

    private String recomputeQualityStatus(UUID deviceId) {
        List<String> latestResults = qualityCheckRepository.findLatestResultsByCheckType(deviceId);
        if (latestResults.isEmpty()) {
            return "PENDING";
        }
        return latestResults.stream().anyMatch("FAIL"::equals) ? "FAILED" : "PASSED";
    }

    private void requireStatus(String status, Set<String> allowed, String message) {
        if (!allowed.contains(status)) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATUS_TRANSITION", message);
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
                        "Active warehouse was not found."));
        if (!warehouse.isActive()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "WAREHOUSE_NOT_FOUND",
                    "Active warehouse was not found.");
        }
    }

    private void insertMovement(UUID deviceId, String movementType, String fromStatus, String toStatus,
                                UUID fromWarehouseId, UUID toWarehouseId, String referenceType, UUID referenceId,
                                String details, UUID actorId, String actorRole) {
        InventoryMovement movement = new InventoryMovement();
        movement.setId(UUID.randomUUID());
        movement.setDeviceId(deviceId);
        movement.setMovementType(movementType);
        movement.setFromStatus(fromStatus);
        movement.setToStatus(toStatus);
        movement.setFromWarehouseId(fromWarehouseId);
        movement.setToWarehouseId(toWarehouseId);
        movement.setReferenceType(referenceType);
        movement.setReferenceId(referenceId);
        movement.setDetails(details);
        movement.setActorId(actorId);
        movement.setActorRole(actorRole);
        movement.setCreatedAt(Instant.now());
        movementRepository.save(movement);
    }

    private String nextUnitCode() {
        return "INV-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
    }

    private List<String> normalizeOptionalList(List<String> values, int expected, String field) {
        if (values == null) {
            return null;
        }
        if (values.size() != expected) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    field + " must contain exactly " + expected + " value(s) matching quantity.");
        }
        return values;
    }

    private String normalizeCurrency(String currency) {
        String normalized = currency == null || currency.isBlank() ? "INR"
                : currency.trim().toUpperCase(Locale.ROOT);
        if (normalized.length() != 3) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CURRENCY", "Currency must be a 3-letter code.");
        }
        return normalized;
    }

    private String required(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", message);
        }
        return value.trim();
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private record PreparedUnit(UUID catalogProductId, String sku, String deviceCategory, String brand,
                                String model, String variant, String storage, Integer purchaseYear,
                                String imei, String serialNumber, BigDecimal unitCost, String currency,
                                String conditionGrade) {
    }
}
