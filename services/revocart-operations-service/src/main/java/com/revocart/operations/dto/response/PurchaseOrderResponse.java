package com.revocart.operations.dto.response;

import com.revocart.operations.dto.response.PurchaseOrderItemResponse;
import com.revocart.operations.dto.response.PurchaseOrderResponse;

import com.revocart.operations.client.InventoryInternalClient;
import com.revocart.operations.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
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

public record PurchaseOrderResponse(UUID id, String poNumber, UUID supplierId, String status,
                                        String currency, BigDecimal subtotal, BigDecimal taxAmount,
                                        BigDecimal shippingAmount, BigDecimal totalAmount,
                                        LocalDate expectedDelivery, UUID warehouseId, String notes,
                                        UUID createdBy, UUID approvedBy, Instant approvedAt, Instant createdAt,
                                        Instant updatedAt, List<PurchaseOrderItemResponse> items) {
    }
