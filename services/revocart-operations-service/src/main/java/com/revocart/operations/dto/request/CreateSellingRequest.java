package com.revocart.operations.dto.request;

import com.revocart.operations.dto.request.CreateSellingRequest;

import com.revocart.operations.client.InventoryInternalClient;
import com.revocart.operations.client.NotificationInternalClient;
import com.revocart.operations.client.PaymentInternalClient;
import com.revocart.operations.exception.ApiException;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.PreparedStatement;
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

public record CreateSellingRequest(
            String deviceCategory, String brand, String model, String variant, String storage,
            Integer purchaseYear, String imeiSerial, Map<String, Object> conditionChecklist,
            List<String> accessories, String customerNotes,
            String visitType, UUID preferredStoreId, Instant preferredStart, Instant preferredEnd,
            String addressLine1, String addressLine2, String city, String state, String pincode,
            String customerName, String customerPhone, String customerEmail
    ) {
    }
