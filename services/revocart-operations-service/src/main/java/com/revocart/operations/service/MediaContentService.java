package com.revocart.operations.service;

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

@Service
public class MediaContentService {

    private static final Set<String> VISIBILITIES = Set.of("PUBLIC", "PRIVATE");
    private static final Set<String> SECTION_TYPES = Set.of("FEATURED_PRODUCTS", "FEATURED_CATEGORIES", "BANNERS", "CAMPAIGNS");

    private final JdbcTemplate jdbc;
    private final AcquisitionUploadService uploadService;
    private final ObjectMapper objectMapper;

    public MediaContentService(JdbcTemplate jdbc, AcquisitionUploadService uploadService, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.uploadService = uploadService;
        this.objectMapper = objectMapper;
    }

    // ------------------------------------------------------------------ Media library

    @Transactional
    public MediaResponse uploadMedia(UUID actorId, MultipartFile file, String title, String altText,
                                     String category, String visibility) {
        String vis = visibility == null || visibility.isBlank() ? "PUBLIC"
                : visibility.trim().toUpperCase(Locale.ROOT);
        if (!VISIBILITIES.contains(vis)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_VISIBILITY",
                    "Visibility must be PUBLIC or PRIVATE.");
        }
        AcquisitionUploadService.StoredFile stored = uploadService.store(file);
        UUID id = UUID.randomUUID();
        try {
            jdbc.update("""
                    INSERT INTO media_assets (id, storage_key, original_filename, content_type, size_bytes, title,
                        alt_text, category, visibility, metadata, active, uploaded_by, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, TRUE, ?, NOW(), NOW())
                    """, id, stored.storageKey(), stored.originalFilename(), stored.contentType(),
                    stored.sizeBytes(), blankToNull(title), blankToNull(altText), blankToNull(category), vis,
                    "{}", actorId);
        } catch (RuntimeException ex) {
            uploadService.deleteQuietly(stored.storageKey());
            throw ex;
        }
        return getMedia(id);
    }

    @Transactional
    public MediaResponse updateMediaMetadata(UUID actorId, UUID mediaId, MediaMetadataRequest request) {
        getMedia(mediaId);
        if (request == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Metadata request is required.");
        }
        jdbc.update("""
                UPDATE media_assets SET title = COALESCE(?, title), alt_text = COALESCE(?, alt_text),
                    category = COALESCE(?, category), metadata = COALESCE(?, metadata), updated_at = NOW()
                WHERE id = ?
                """, blankToNull(request.title()), blankToNull(request.altText()), blankToNull(request.category()),
                request.metadata() == null ? null : toJson(request.metadata()), mediaId);
        return getMedia(mediaId);
    }

    @Transactional
    public MediaResponse setMediaActive(UUID actorId, UUID mediaId, boolean active) {
        getMedia(mediaId);
        jdbc.update("UPDATE media_assets SET active = ?, updated_at = NOW() WHERE id = ?", active, mediaId);
        return getMedia(mediaId);
    }

    @Transactional
    public void deleteMedia(UUID actorId, UUID mediaId) {
        MediaResponse media = getMedia(mediaId);
        long references = countReferences(mediaId);
        if (references > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "MEDIA_REFERENCED",
                    "Media is still referenced by " + references + " banner, section or attachment record(s).");
        }
        List<String> keys = jdbc.query("SELECT storage_key FROM media_assets WHERE id = ?",
                (rs, n) -> rs.getString("storage_key"), mediaId);
        jdbc.update("DELETE FROM media_assets WHERE id = ?", mediaId);
        if (!keys.isEmpty()) {
            uploadService.deleteQuietly(keys.get(0));
        }
    }

    @Transactional(readOnly = true)
    public Map<String, Object> listMedia(String query, String visibility, String category, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 100));
        int safePage = Math.max(0, page);
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        List<Object> params = new ArrayList<>();
        if (!isBlank(query)) {
            String like = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
            where.append(" AND (LOWER(COALESCE(title, '')) LIKE ? OR LOWER(COALESCE(original_filename, '')) LIKE ? OR LOWER(COALESCE(category, '')) LIKE ?)");
            params.add(like);
            params.add(like);
            params.add(like);
        }
        if (!isBlank(visibility)) {
            where.append(" AND visibility = ?");
            params.add(visibility.trim().toUpperCase(Locale.ROOT));
        }
        if (!isBlank(category)) {
            where.append(" AND category = ?");
            params.add(category.trim());
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM media_assets" + where, Long.class, params.toArray());
        long totalElements = total == null ? 0 : total;
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(safeSize);
        pageParams.add(safePage * safeSize);
        List<MediaResponse> content = jdbc.query(
                "SELECT * FROM media_assets" + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                (rs, n) -> mapMedia(rs), pageParams.toArray()).stream()
                .map(m -> new MediaResponse(m.id(), m.storageKey(), m.originalFilename(), m.contentType(),
                        m.sizeBytes(), m.title(), m.altText(), m.category(), m.visibility(), m.metadata(),
                        m.active(), m.uploadedBy(), m.createdAt(), m.updatedAt(), m.referenceCount(),
                        "/api/v1/media/" + m.id() + "/content")).toList();
        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / safeSize);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("content", content);
        result.put("page", safePage);
        result.put("size", safeSize);
        result.put("totalElements", totalElements);
        result.put("totalPages", totalPages);
        result.put("first", safePage == 0);
        result.put("last", totalPages == 0 || safePage >= totalPages - 1);
        return result;
    }

    @Transactional(readOnly = true)
    public MediaResponse getMedia(UUID mediaId) {
        List<MediaRow> rows = jdbc.query("SELECT * FROM media_assets WHERE id = ?",
                (rs, n) -> mapMedia(rs), mediaId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "MEDIA_NOT_FOUND", "Media asset was not found.");
        }
        MediaRow m = rows.get(0);
        int refs = countReferences(mediaId);
        return new MediaResponse(m.id(), m.storageKey(), m.originalFilename(), m.contentType(), m.sizeBytes(),
                m.title(), m.altText(), m.category(), m.visibility(), m.metadata(), m.active(), m.uploadedBy(),
                m.createdAt(), m.updatedAt(), refs, "/api/v1/media/" + m.id() + "/content");
    }

    @Transactional(readOnly = true)
    public MediaDownload loadMediaContent(UUID mediaId, UUID authenticatedUserId, boolean admin) {
        MediaRow m = loadMediaRow(mediaId);
        if (!m.active()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "MEDIA_NOT_FOUND", "Media asset was not found.");
        }
        if ("PRIVATE".equals(m.visibility())) {
            if (!admin && (authenticatedUserId == null || !authenticatedUserId.equals(m.uploadedBy()))) {
                throw new ApiException(HttpStatus.FORBIDDEN, "MEDIA_ACCESS_DENIED",
                        "You do not have access to this private media asset.");
            }
        }
        Resource resource = uploadService.load(m.storageKey());
        return new MediaDownload(resource, m.contentType(), m.originalFilename());
    }

    // ------------------------------------------------------------------ Banners / campaigns

    @Transactional
    public BannerResponse createBanner(UUID actorId, BannerRequest request) {
        validateBanner(request);
        MediaResponse media = getMedia(request.imageMediaId());
        if (!"PUBLIC".equals(media.visibility())) {
            throw new ApiException(HttpStatus.CONFLICT, "BANNER_MEDIA_NOT_PUBLIC",
                    "Banner media must be a public media asset.");
        }
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO banners (id, title, image_media_id, target_url, starts_at, ends_at, display_order,
                    active, created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, TRUE, ?, NOW(), NOW())
                """, id, request.title().trim(), request.imageMediaId(), blankToNull(request.targetUrl()),
                timestamp(request.startsAt()), timestamp(request.endsAt()), request.displayOrder() == null ? 0 : request.displayOrder(),
                actorId);
        return getBanner(id);
    }

    @Transactional
    public BannerResponse updateBanner(UUID actorId, UUID bannerId, BannerRequest request) {
        getBanner(bannerId);
        validateBanner(request);
        MediaResponse media = getMedia(request.imageMediaId());
        if (!"PUBLIC".equals(media.visibility())) {
            throw new ApiException(HttpStatus.CONFLICT, "BANNER_MEDIA_NOT_PUBLIC",
                    "Banner media must be a public media asset.");
        }
        jdbc.update("""
                UPDATE banners SET title = ?, image_media_id = ?, target_url = ?, starts_at = ?, ends_at = ?,
                    display_order = ?, updated_at = NOW() WHERE id = ?
                """, request.title().trim(), request.imageMediaId(), blankToNull(request.targetUrl()),
                timestamp(request.startsAt()), timestamp(request.endsAt()),
                request.displayOrder() == null ? 0 : request.displayOrder(), bannerId);
        return getBanner(bannerId);
    }

    @Transactional
    public BannerResponse setBannerActive(UUID actorId, UUID bannerId, boolean active) {
        getBanner(bannerId);
        jdbc.update("UPDATE banners SET active = ?, updated_at = NOW() WHERE id = ?", active, bannerId);
        return getBanner(bannerId);
    }

    @Transactional(readOnly = true)
    public List<BannerResponse> listBanners(boolean publicOnly) {
        String where = publicOnly
                ? " WHERE active = TRUE AND (starts_at IS NULL OR starts_at <= NOW()) AND (ends_at IS NULL OR ends_at >= NOW())"
                : "";
        return jdbc.query("SELECT * FROM banners" + where + " ORDER BY display_order, created_at DESC",
                (rs, n) -> mapBanner(rs));
    }

    @Transactional(readOnly = true)
    public BannerResponse getBanner(UUID id) {
        List<BannerResponse> rows = jdbc.query("SELECT * FROM banners WHERE id = ?",
                (rs, n) -> mapBanner(rs), id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "BANNER_NOT_FOUND", "Banner was not found.");
        }
        return rows.get(0);
    }

    @Transactional
    public CampaignResponse createCampaign(UUID actorId, CampaignRequest request) {
        validateCampaign(request);
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO campaigns (id, name, description, starts_at, ends_at, active, created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, TRUE, ?, NOW(), NOW())
                """, id, request.name().trim(), blankToNull(request.description()),
                timestamp(request.startsAt()), timestamp(request.endsAt()), actorId);
        return getCampaign(id);
    }

    @Transactional
    public CampaignResponse updateCampaign(UUID actorId, UUID campaignId, CampaignRequest request) {
        getCampaign(campaignId);
        validateCampaign(request);
        jdbc.update("""
                UPDATE campaigns SET name = ?, description = ?, starts_at = ?, ends_at = ?, updated_at = NOW()
                WHERE id = ?
                """, request.name().trim(), blankToNull(request.description()),
                timestamp(request.startsAt()), timestamp(request.endsAt()), campaignId);
        return getCampaign(campaignId);
    }

    @Transactional
    public CampaignResponse setCampaignActive(UUID actorId, UUID campaignId, boolean active) {
        getCampaign(campaignId);
        jdbc.update("UPDATE campaigns SET active = ?, updated_at = NOW() WHERE id = ?", active, campaignId);
        return getCampaign(campaignId);
    }

    @Transactional(readOnly = true)
    public List<CampaignResponse> listCampaigns(boolean publicOnly) {
        String where = publicOnly
                ? " WHERE active = TRUE AND (starts_at IS NULL OR starts_at <= NOW()) AND (ends_at IS NULL OR ends_at >= NOW())"
                : "";
        return jdbc.query("SELECT * FROM campaigns" + where + " ORDER BY created_at DESC",
                (rs, n) -> mapCampaign(rs));
    }

    @Transactional(readOnly = true)
    public CampaignResponse getCampaign(UUID id) {
        List<CampaignResponse> rows = jdbc.query("SELECT * FROM campaigns WHERE id = ?",
                (rs, n) -> mapCampaign(rs), id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CAMPAIGN_NOT_FOUND", "Campaign was not found.");
        }
        return rows.get(0);
    }

    // ------------------------------------------------------------------ Homepage sections

    @Transactional
    public SectionResponse createSection(UUID actorId, SectionRequest request) {
        validateSection(request);
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO homepage_sections (id, section_key, title, section_type, display_order, starts_at,
                    ends_at, active, created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, TRUE, ?, NOW(), NOW())
                """, id, request.sectionKey().trim(), request.title().trim(),
                request.sectionType().trim().toUpperCase(Locale.ROOT),
                request.displayOrder() == null ? 0 : request.displayOrder(),
                timestamp(request.startsAt()), timestamp(request.endsAt()), actorId);
        return getSection(id);
    }

    @Transactional
    public SectionResponse updateSection(UUID actorId, UUID sectionId, SectionRequest request) {
        getSection(sectionId);
        validateSection(request);
        jdbc.update("""
                UPDATE homepage_sections SET section_key = ?, title = ?, section_type = ?, display_order = ?,
                    starts_at = ?, ends_at = ?, updated_at = NOW() WHERE id = ?
                """, request.sectionKey().trim(), request.title().trim(),
                request.sectionType().trim().toUpperCase(Locale.ROOT),
                request.displayOrder() == null ? 0 : request.displayOrder(),
                timestamp(request.startsAt()), timestamp(request.endsAt()), sectionId);
        return getSection(sectionId);
    }

    @Transactional
    public SectionResponse setSectionActive(UUID actorId, UUID sectionId, boolean active) {
        getSection(sectionId);
        jdbc.update("UPDATE homepage_sections SET active = ?, updated_at = NOW() WHERE id = ?", active, sectionId);
        return getSection(sectionId);
    }

    @Transactional(readOnly = true)
    public List<SectionResponse> listSections(boolean publicOnly) {
        String where = publicOnly
                ? " WHERE active = TRUE AND (starts_at IS NULL OR starts_at <= NOW()) AND (ends_at IS NULL OR ends_at >= NOW())"
                : "";
        return jdbc.query("SELECT * FROM homepage_sections" + where + " ORDER BY display_order, created_at",
                (rs, n) -> mapSection(rs)).stream().map(this::withItems).toList();
    }

    @Transactional(readOnly = true)
    public SectionResponse getSection(UUID id) {
        List<SectionResponse> rows = jdbc.query("SELECT * FROM homepage_sections WHERE id = ?",
                (rs, n) -> mapSection(rs), id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "HOMEPAGE_SECTION_NOT_FOUND",
                    "Homepage section was not found.");
        }
        return withItems(rows.get(0));
    }

    @Transactional
    public SectionResponse addSectionItem(UUID actorId, UUID sectionId, SectionItemRequest request) {
        getSection(sectionId);
        if (request == null || (request.productId() == null && request.categoryId() == null
                && request.bannerId() == null && request.campaignId() == null && request.mediaId() == null)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Section item needs at least one product, category, banner, campaign or media reference.");
        }
        if (request.bannerId() != null) {
            getBanner(request.bannerId());
        }
        if (request.campaignId() != null) {
            getCampaign(request.campaignId());
        }
        if (request.mediaId() != null) {
            getMedia(request.mediaId());
        }
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO homepage_section_items (id, section_id, product_id, category_id, banner_id,
                    campaign_id, media_id, display_order, active, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, TRUE, NOW())
                """, id, sectionId, request.productId(), request.categoryId(), request.bannerId(),
                request.campaignId(), request.mediaId(), request.displayOrder() == null ? 0 : request.displayOrder());
        return getSection(sectionId);
    }

    @Transactional
    public SectionResponse removeSectionItem(UUID actorId, UUID sectionId, UUID itemId) {
        getSection(sectionId);
        int deleted = jdbc.update("DELETE FROM homepage_section_items WHERE id = ? AND section_id = ?", itemId, sectionId);
        if (deleted == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "SECTION_ITEM_NOT_FOUND", "Section item was not found.");
        }
        return getSection(sectionId);
    }

    @Transactional
    public SectionResponse setSectionItemActive(UUID actorId, UUID sectionId, UUID itemId, boolean active) {
        getSection(sectionId);
        int updated = jdbc.update("UPDATE homepage_section_items SET active = ? WHERE id = ? AND section_id = ?",
                active, itemId, sectionId);
        if (updated == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "SECTION_ITEM_NOT_FOUND", "Section item was not found.");
        }
        return getSection(sectionId);
    }

    @Transactional(readOnly = true)
    public List<SectionResponse> publicHomepage() {
        List<SectionResponse> sections = listSections(true);
        List<SectionResponse> rendered = new ArrayList<>();
        for (SectionResponse section : sections) {
            List<SectionItemResponse> visible = new ArrayList<>();
            for (SectionItemResponse item : section.items()) {
                if (!item.active()) {
                    continue;
                }
                if (item.bannerId() != null && !bannerActiveNow(item.bannerId())) {
                    continue;
                }
                if (item.campaignId() != null && !campaignActiveNow(item.campaignId())) {
                    continue;
                }
                visible.add(item);
            }
            rendered.add(new SectionResponse(section.id(), section.sectionKey(), section.title(),
                    section.sectionType(), section.displayOrder(), section.startsAt(), section.endsAt(),
                    section.active(), section.createdBy(), section.createdAt(), section.updatedAt(), visible));
        }
        return rendered;
    }

    private SectionResponse withItems(SectionResponse section) {
        List<SectionItemResponse> items = jdbc.query("""
                SELECT * FROM homepage_section_items WHERE section_id = ? ORDER BY display_order, created_at
                """, (rs, n) -> new SectionItemResponse(rs.getObject("id", UUID.class),
                rs.getObject("product_id", UUID.class), rs.getObject("category_id", UUID.class),
                rs.getObject("banner_id", UUID.class), rs.getObject("campaign_id", UUID.class),
                rs.getObject("media_id", UUID.class), rs.getInt("display_order"), rs.getBoolean("active")),
                section.id());
        return new SectionResponse(section.id(), section.sectionKey(), section.title(), section.sectionType(),
                section.displayOrder(), section.startsAt(), section.endsAt(), section.active(),
                section.createdBy(), section.createdAt(), section.updatedAt(), items);
    }

    private boolean bannerActiveNow(UUID bannerId) {
        Long count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM banners WHERE id = ? AND active = TRUE
                  AND (starts_at IS NULL OR starts_at <= NOW()) AND (ends_at IS NULL OR ends_at >= NOW())
                """, Long.class, bannerId);
        return count != null && count > 0;
    }

    private boolean campaignActiveNow(UUID campaignId) {
        Long count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM campaigns WHERE id = ? AND active = TRUE
                  AND (starts_at IS NULL OR starts_at <= NOW()) AND (ends_at IS NULL OR ends_at >= NOW())
                """, Long.class, campaignId);
        return count != null && count > 0;
    }

    private int countReferences(UUID mediaId) {
        Integer count = jdbc.queryForObject("""
                SELECT (SELECT COUNT(*) FROM banners WHERE image_media_id = ?)
                     + (SELECT COUNT(*) FROM homepage_section_items WHERE media_id = ?)
                     + (SELECT COUNT(*) FROM selling_request_attachments a JOIN media_assets m ON m.storage_key = a.storage_key WHERE m.id = ?)
                """, Integer.class, mediaId, mediaId, mediaId);
        return count == null ? 0 : count;
    }

    private MediaRow loadMediaRow(UUID mediaId) {
        List<MediaRow> rows = jdbc.query("SELECT * FROM media_assets WHERE id = ?",
                (rs, n) -> mapMediaRow(rs), mediaId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "MEDIA_NOT_FOUND", "Media asset was not found.");
        }
        return rows.get(0);
    }

    private MediaRow mapMedia(ResultSet rs) throws SQLException {
        return mapMediaRow(rs);
    }

    private MediaRow mapMediaRow(ResultSet rs) throws SQLException {
        return new MediaRow(rs.getObject("id", UUID.class), rs.getString("storage_key"),
                rs.getString("original_filename"), rs.getString("content_type"), rs.getLong("size_bytes"),
                rs.getString("title"), rs.getString("alt_text"), rs.getString("category"),
                rs.getString("visibility"), rs.getString("metadata"), rs.getBoolean("active"),
                rs.getObject("uploaded_by", UUID.class), toInstant(rs.getTimestamp("created_at")),
                toInstant(rs.getTimestamp("updated_at")));
    }

    private BannerResponse mapBanner(ResultSet rs) throws SQLException {
        UUID id = rs.getObject("id", UUID.class);
        return new BannerResponse(id, rs.getString("title"), rs.getObject("image_media_id", UUID.class),
                "/api/v1/media/" + rs.getObject("image_media_id", UUID.class) + "/content",
                rs.getString("target_url"), toInstant(rs.getTimestamp("starts_at")),
                toInstant(rs.getTimestamp("ends_at")), rs.getInt("display_order"), rs.getBoolean("active"),
                rs.getObject("created_by", UUID.class), toInstant(rs.getTimestamp("created_at")),
                toInstant(rs.getTimestamp("updated_at")));
    }

    private CampaignResponse mapCampaign(ResultSet rs) throws SQLException {
        return new CampaignResponse(rs.getObject("id", UUID.class), rs.getString("name"),
                rs.getString("description"), toInstant(rs.getTimestamp("starts_at")),
                toInstant(rs.getTimestamp("ends_at")), rs.getBoolean("active"),
                rs.getObject("created_by", UUID.class), toInstant(rs.getTimestamp("created_at")),
                toInstant(rs.getTimestamp("updated_at")));
    }

    private SectionResponse mapSection(ResultSet rs) throws SQLException {
        return new SectionResponse(rs.getObject("id", UUID.class), rs.getString("section_key"),
                rs.getString("title"), rs.getString("section_type"), rs.getInt("display_order"),
                toInstant(rs.getTimestamp("starts_at")), toInstant(rs.getTimestamp("ends_at")),
                rs.getBoolean("active"), rs.getObject("created_by", UUID.class),
                toInstant(rs.getTimestamp("created_at")), toInstant(rs.getTimestamp("updated_at")), List.of());
    }

    private void validateBanner(BannerRequest request) {
        if (request == null || isBlank(request.title()) || request.imageMediaId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Banner title and image are required.");
        }
        validateSchedule(request.startsAt(), request.endsAt());
    }

    private void validateCampaign(CampaignRequest request) {
        if (request == null || isBlank(request.name())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Campaign name is required.");
        }
        validateSchedule(request.startsAt(), request.endsAt());
    }

    private void validateSection(SectionRequest request) {
        if (request == null || isBlank(request.sectionKey()) || isBlank(request.title())
                || isBlank(request.sectionType())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Section key, title and type are required.");
        }
        if (!SECTION_TYPES.contains(request.sectionType().trim().toUpperCase(Locale.ROOT))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SECTION_TYPE", "Unsupported homepage section type.");
        }
        validateSchedule(request.startsAt(), request.endsAt());
    }

    private void validateSchedule(String startsAt, String endsAt) {
        Instant start = parseInstant(startsAt);
        Instant end = parseInstant(endsAt);
        if (start != null && end != null && !end.isAfter(start)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "End time must be after start time.");
        }
    }

    private Timestamp timestamp(String value) {
        Instant instant = parseInstant(value);
        return instant == null ? null : Timestamp.from(instant);
    }

    private Instant parseInstant(String value) {
        if (isBlank(value)) {
            return null;
        }
        try {
            return OffsetDateTime.parse(value.trim()).toInstant();
        } catch (RuntimeException ex) {
            try {
                return Instant.parse(value.trim());
            } catch (RuntimeException ignored) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_TIMESTAMP",
                        "Timestamp must use ISO-8601 format.");
            }
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (RuntimeException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Metadata is not valid JSON.");
        }
    }

    private Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private record MediaRow(UUID id, String storageKey, String originalFilename, String contentType, long sizeBytes,
                            String title, String altText, String category, String visibility, String metadata,
                            boolean active, UUID uploadedBy, Instant createdAt, Instant updatedAt) {
    }

    public record MediaMetadataRequest(String title, String altText, String category, Map<String, Object> metadata) {
    }

    public record MediaResponse(UUID id, String storageKey, String originalFilename, String contentType,
                                long sizeBytes, String title, String altText, String category, String visibility,
                                String metadata, boolean active, UUID uploadedBy, Instant createdAt,
                                Instant updatedAt, int referenceCount, String contentUrl) {
    }

    public record MediaDownload(Resource resource, String contentType, String filename) {
    }

    public record BannerRequest(String title, UUID imageMediaId, String targetUrl, String startsAt, String endsAt,
                                Integer displayOrder) {
    }

    public record BannerResponse(UUID id, String title, UUID imageMediaId, String imageUrl, String targetUrl,
                                 Instant startsAt, Instant endsAt, int displayOrder, boolean active,
                                 UUID createdBy, Instant createdAt, Instant updatedAt) {
    }

    public record CampaignRequest(String name, String description, String startsAt, String endsAt) {
    }

    public record CampaignResponse(UUID id, String name, String description, Instant startsAt, Instant endsAt,
                                   boolean active, UUID createdBy, Instant createdAt, Instant updatedAt) {
    }

    public record SectionRequest(String sectionKey, String title, String sectionType, Integer displayOrder,
                                 String startsAt, String endsAt) {
    }

    public record SectionItemRequest(UUID productId, UUID categoryId, UUID bannerId, UUID campaignId,
                                     UUID mediaId, Integer displayOrder) {
    }

    public record SectionItemResponse(UUID id, UUID productId, UUID categoryId, UUID bannerId, UUID campaignId,
                                      UUID mediaId, int displayOrder, boolean active) {
    }

    public record SectionResponse(UUID id, String sectionKey, String title, String sectionType, int displayOrder,
                                  Instant startsAt, Instant endsAt, boolean active, UUID createdBy,
                                  Instant createdAt, Instant updatedAt, List<SectionItemResponse> items) {
    }
}
