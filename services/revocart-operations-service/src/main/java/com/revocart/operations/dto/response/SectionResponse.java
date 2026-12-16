package com.revocart.operations.dto.response;

import com.revocart.operations.dto.response.SectionItemResponse;
import com.revocart.operations.dto.response.SectionResponse;

import com.revocart.operations.exception.ApiException;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.ObjectMapper;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public record SectionResponse(UUID id, String sectionKey, String title, String sectionType, int displayOrder,
                                  Instant startsAt, Instant endsAt, boolean active, UUID createdBy,
                                  Instant createdAt, Instant updatedAt, List<SectionItemResponse> items) {
    }
