package com.revocart.identity.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class AdminCustomerService {

    private final JdbcTemplate jdbcTemplate;

    public AdminCustomerService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(readOnly = true)
    public CustomerPage listCustomers(String query, String status, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 100));
        int safePage = Math.max(0, page);
        StringBuilder where = new StringBuilder("""
                FROM user_accounts u
                JOIN user_roles ur ON ur.user_id = u.id
                JOIN roles r ON r.id = ur.role_id AND r.code = 'BUYER'
                WHERE 1 = 1
                """);
        List<Object> params = new ArrayList<>();
        if (query != null && !query.isBlank()) {
            String pattern = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
            where.append(" AND (LOWER(u.full_name) LIKE ? OR LOWER(COALESCE(u.email, '')) LIKE ? OR COALESCE(u.phone, '') LIKE ?)");
            params.add(pattern);
            params.add(pattern);
            params.add("%" + query.trim() + "%");
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND u.account_status = ?");
            params.add(status.trim().toUpperCase(Locale.ROOT));
        }

        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(DISTINCT u.id) " + where,
                Long.class,
                params.toArray()
        );
        long totalElements = total == null ? 0 : total;

        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(safeSize);
        pageParams.add(safePage * safeSize);
        List<CustomerSummary> content = jdbcTemplate.query("""
                SELECT DISTINCT u.id, u.full_name, u.email, u.phone, u.account_status,
                       u.is_internal_staff, u.created_at
                """ + where + " ORDER BY u.created_at DESC LIMIT ? OFFSET ?",
                (rs, rowNum) -> new CustomerSummary(
                        rs.getObject("id", UUID.class),
                        rs.getString("full_name"),
                        rs.getString("email"),
                        rs.getString("phone"),
                        rs.getString("account_status"),
                        rs.getBoolean("is_internal_staff"),
                        toInstant(rs.getTimestamp("created_at"))
                ),
                pageParams.toArray()
        );

        int totalPages = safeSize == 0 ? 0 : (int) Math.ceil((double) totalElements / safeSize);
        return new CustomerPage(content, safePage, safeSize, totalElements, totalPages,
                safePage == 0, safePage >= totalPages - 1 || totalPages == 0);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> stats() {
        Long total = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM user_accounts", Long.class);
        Long buyers = jdbcTemplate.queryForObject("""
                SELECT COUNT(DISTINCT ur.user_id)
                FROM user_roles ur JOIN roles r ON r.id = ur.role_id
                WHERE r.code = 'BUYER'
                """, Long.class);
        Long admins = jdbcTemplate.queryForObject("""
                SELECT COUNT(DISTINCT ur.user_id)
                FROM user_roles ur JOIN roles r ON r.id = ur.role_id
                WHERE r.code = 'ADMIN'
                """, Long.class);
        Long active = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user_accounts WHERE account_status = 'ACTIVE'", Long.class);
        return Map.of(
                "totalUsers", total == null ? 0 : total,
                "buyers", buyers == null ? 0 : buyers,
                "admins", admins == null ? 0 : admins,
                "activeAccounts", active == null ? 0 : active
        );
    }

    private Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    public record CustomerSummary(
            UUID userId,
            String fullName,
            String email,
            String phone,
            String accountStatus,
            boolean internalStaff,
            Instant createdAt
    ) {
    }

    public record CustomerPage(
            List<CustomerSummary> content,
            int page,
            int size,
            long totalElements,
            int totalPages,
            boolean first,
            boolean last
    ) {
    }
}
