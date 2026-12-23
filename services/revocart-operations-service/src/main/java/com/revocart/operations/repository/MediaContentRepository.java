package com.revocart.operations.repository;

import com.revocart.operations.service.AcquisitionUploadService;
import com.revocart.operations.storage.StorageVisibility;

import com.revocart.operations.dto.request.BannerRequest;
import com.revocart.operations.dto.request.CampaignRequest;
import com.revocart.operations.dto.request.MediaMetadataRequest;
import com.revocart.operations.dto.request.SectionItemRequest;
import com.revocart.operations.dto.request.SectionRequest;
import com.revocart.operations.dto.response.BannerResponse;
import com.revocart.operations.dto.response.CampaignResponse;
import com.revocart.operations.dto.response.MediaDownload;
import com.revocart.operations.dto.response.MediaResponse;
import com.revocart.operations.dto.response.SectionItemResponse;
import com.revocart.operations.dto.response.SectionResponse;
import com.revocart.operations.dto.response.StoredFile;

import com.revocart.operations.exception.ApiException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.Tuple;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.ObjectMapper;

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
public class MediaContentRepository {

    private static final Set<String> VISIBILITIES = Set.of("PUBLIC", "PRIVATE");
    private static final Set<String> SECTION_TYPES = Set.of("FEATURED_PRODUCTS", "FEATURED_CATEGORIES", "BANNERS", "CAMPAIGNS");

    private final EntityManager em;
    private final AcquisitionUploadService uploadService;
    private final ObjectMapper objectMapper;

    public MediaContentRepository(EntityManager em, AcquisitionUploadService uploadService, ObjectMapper objectMapper) {
        this.em = em;
        this.uploadService = uploadService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public MediaResponse uploadMedia(UUID actorId, MultipartFile file, String title, String altText,
                                     String category, String visibility) {
        String vis = visibility == null || visibility.isBlank() ? "PUBLIC"
                : visibility.trim().toUpperCase(Locale.ROOT);
        if (!VISIBILITIES.contains(vis)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_VISIBILITY",
                    "Visibility must be PUBLIC or PRIVATE.");
        }
        StorageVisibility storageVisibility = StorageVisibility.from(vis);
        StoredFile stored = uploadService.store(file, storageVisibility);
        UUID id = UUID.randomUUID();
        try {
            em.createNativeQuery("""
                    INSERT INTO media_assets (id, storage_key, original_filename, content_type, size_bytes, title,
                        alt_text, category, visibility, storage_bucket, metadata, active, uploaded_by,
                        created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, TRUE, ?, NOW(), NOW())
                    """)
                    .setParameter(1, id).setParameter(2, stored.storageKey()).setParameter(3, stored.originalFilename())
                    .setParameter(4, stored.contentType()).setParameter(5, stored.sizeBytes())
                    .setParameter(6, blankToNull(title)).setParameter(7, blankToNull(altText))
                    .setParameter(8, blankToNull(category)).setParameter(9, vis)
                    .setParameter(10, stored.bucket()).setParameter(11, "{}")
                    .setParameter(12, actorId).executeUpdate();
        } catch (RuntimeException ex) {
            uploadService.deleteQuietly(stored.storageKey(), storageVisibility, stored.bucket());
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
        em.createNativeQuery("""
                UPDATE media_assets SET title = COALESCE(?, title), alt_text = COALESCE(?, alt_text),
                    category = COALESCE(?, category), metadata = COALESCE(?, metadata), updated_at = NOW()
                WHERE id = ?
                """)
                .setParameter(1, blankToNull(request.title())).setParameter(2, blankToNull(request.altText()))
                .setParameter(3, blankToNull(request.category()))
                .setParameter(4, request.metadata() == null ? null : toJson(request.metadata()))
                .setParameter(5, mediaId).executeUpdate();
        return getMedia(mediaId);
    }

    @Transactional
    public MediaResponse setMediaActive(UUID actorId, UUID mediaId, boolean active) {
        getMedia(mediaId);
        em.createNativeQuery("UPDATE media_assets SET active = ?, updated_at = NOW() WHERE id = ?")
                .setParameter(1, active).setParameter(2, mediaId).executeUpdate();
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
        MediaRow mediaRow = loadMediaRow(mediaId);
        em.createNativeQuery("DELETE FROM media_assets WHERE id = ?").setParameter(1, mediaId).executeUpdate();
        uploadService.deleteQuietly(mediaRow.storageKey(), StorageVisibility.from(mediaRow.visibility()),
                mediaRow.storageBucket());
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
            params.add(like); params.add(like); params.add(like);
        }
        if (!isBlank(visibility)) {
            where.append(" AND visibility = ?");
            params.add(visibility.trim().toUpperCase(Locale.ROOT));
        }
        if (!isBlank(category)) {
            where.append(" AND category = ?");
            params.add(category.trim());
        }
        Long total = singleLong("SELECT COUNT(*) FROM media_assets" + where, params.toArray());
        long totalElements = total == null ? 0 : total;
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(safeSize); pageParams.add(safePage * safeSize);
        Query q = em.createNativeQuery("SELECT * FROM media_assets" + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?", Tuple.class);
        for (int i = 0; i < pageParams.size(); i++) q.setParameter(i + 1, pageParams.get(i));
        List<Tuple> rows = q.getResultList();
        List<MediaResponse> content = new ArrayList<>();
        for (Tuple t : rows) {
            MediaRow m = mapMediaRow(t);
            content.add(new MediaResponse(m.id(), m.storageKey(), m.originalFilename(), m.contentType(),
                    m.sizeBytes(), m.title(), m.altText(), m.category(), m.visibility(), m.metadata(),
                    m.active(), m.uploadedBy(), m.createdAt(), m.updatedAt(), 0,
                    "/api/v1/media/" + m.id() + "/content"));
        }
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
        List<MediaRow> rows = queryMediaRows("SELECT * FROM media_assets WHERE id = ?", mediaId);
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
        Resource resource = uploadService.load(m.storageKey(), StorageVisibility.from(m.visibility()),
                m.storageBucket());
        return new MediaDownload(resource, m.contentType(), m.originalFilename());
    }

    @Transactional
    public BannerResponse createBanner(UUID actorId, BannerRequest request) {
        validateBanner(request);
        MediaResponse media = getMedia(request.imageMediaId());
        if (!"PUBLIC".equals(media.visibility())) {
            throw new ApiException(HttpStatus.CONFLICT, "BANNER_MEDIA_NOT_PUBLIC",
                    "Banner media must be a public media asset.");
        }
        UUID id = UUID.randomUUID();
        em.createNativeQuery("""
                INSERT INTO banners (id, title, image_media_id, target_url, starts_at, ends_at, display_order,
                    active, created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, TRUE, ?, NOW(), NOW())
                """)
                .setParameter(1, id).setParameter(2, request.title().trim())
                .setParameter(3, request.imageMediaId()).setParameter(4, blankToNull(request.targetUrl()))
                .setParameter(5, timestamp(request.startsAt())).setParameter(6, timestamp(request.endsAt()))
                .setParameter(7, request.displayOrder() == null ? 0 : request.displayOrder())
                .setParameter(8, actorId).executeUpdate();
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
        em.createNativeQuery("""
                UPDATE banners SET title = ?, image_media_id = ?, target_url = ?, starts_at = ?, ends_at = ?,
                    display_order = ?, updated_at = NOW() WHERE id = ?
                """)
                .setParameter(1, request.title().trim()).setParameter(2, request.imageMediaId())
                .setParameter(3, blankToNull(request.targetUrl())).setParameter(4, timestamp(request.startsAt()))
                .setParameter(5, timestamp(request.endsAt()))
                .setParameter(6, request.displayOrder() == null ? 0 : request.displayOrder())
                .setParameter(7, bannerId).executeUpdate();
        return getBanner(bannerId);
    }

    @Transactional
    public BannerResponse setBannerActive(UUID actorId, UUID bannerId, boolean active) {
        getBanner(bannerId);
        em.createNativeQuery("UPDATE banners SET active = ?, updated_at = NOW() WHERE id = ?")
                .setParameter(1, active).setParameter(2, bannerId).executeUpdate();
        return getBanner(bannerId);
    }

    @Transactional(readOnly = true)
    public List<BannerResponse> listBanners(boolean publicOnly) {
        String where = publicOnly
                ? " WHERE active = TRUE AND (starts_at IS NULL OR starts_at <= NOW()) AND (ends_at IS NULL OR ends_at >= NOW())"
                : "";
        List<Tuple> rows = queryTuples("SELECT * FROM banners" + where + " ORDER BY display_order, created_at DESC");
        List<BannerResponse> result = new ArrayList<>();
        for (Tuple t : rows) result.add(mapBanner(t));
        return result;
    }

    @Transactional(readOnly = true)
    public BannerResponse getBanner(UUID id) {
        List<Tuple> rows = queryTuples("SELECT * FROM banners WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "BANNER_NOT_FOUND", "Banner was not found.");
        }
        return mapBanner(rows.get(0));
    }

    @Transactional
    public CampaignResponse createCampaign(UUID actorId, CampaignRequest request) {
        validateCampaign(request);
        UUID id = UUID.randomUUID();
        em.createNativeQuery("""
                INSERT INTO campaigns (id, name, description, starts_at, ends_at, active, created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, TRUE, ?, NOW(), NOW())
                """)
                .setParameter(1, id).setParameter(2, request.name().trim())
                .setParameter(3, blankToNull(request.description())).setParameter(4, timestamp(request.startsAt()))
                .setParameter(5, timestamp(request.endsAt())).setParameter(6, actorId).executeUpdate();
        return getCampaign(id);
    }

    @Transactional
    public CampaignResponse updateCampaign(UUID actorId, UUID campaignId, CampaignRequest request) {
        getCampaign(campaignId);
        validateCampaign(request);
        em.createNativeQuery("""
                UPDATE campaigns SET name = ?, description = ?, starts_at = ?, ends_at = ?, updated_at = NOW()
                WHERE id = ?
                """)
                .setParameter(1, request.name().trim()).setParameter(2, blankToNull(request.description()))
                .setParameter(3, timestamp(request.startsAt())).setParameter(4, timestamp(request.endsAt()))
                .setParameter(5, campaignId).executeUpdate();
        return getCampaign(campaignId);
    }

    @Transactional
    public CampaignResponse setCampaignActive(UUID actorId, UUID campaignId, boolean active) {
        getCampaign(campaignId);
        em.createNativeQuery("UPDATE campaigns SET active = ?, updated_at = NOW() WHERE id = ?")
                .setParameter(1, active).setParameter(2, campaignId).executeUpdate();
        return getCampaign(campaignId);
    }

    @Transactional(readOnly = true)
    public List<CampaignResponse> listCampaigns(boolean publicOnly) {
        String where = publicOnly
                ? " WHERE active = TRUE AND (starts_at IS NULL OR starts_at <= NOW()) AND (ends_at IS NULL OR ends_at >= NOW())"
                : "";
        List<Tuple> rows = queryTuples("SELECT * FROM campaigns" + where + " ORDER BY created_at DESC");
        List<CampaignResponse> result = new ArrayList<>();
        for (Tuple t : rows) result.add(mapCampaign(t));
        return result;
    }

    @Transactional(readOnly = true)
    public CampaignResponse getCampaign(UUID id) {
        List<Tuple> rows = queryTuples("SELECT * FROM campaigns WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CAMPAIGN_NOT_FOUND", "Campaign was not found.");
        }
        return mapCampaign(rows.get(0));
    }

    @Transactional
    public SectionResponse createSection(UUID actorId, SectionRequest request) {
        validateSection(request);
        UUID id = UUID.randomUUID();
        em.createNativeQuery("""
                INSERT INTO homepage_sections (id, section_key, title, section_type, display_order, starts_at,
                    ends_at, active, created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, TRUE, ?, NOW(), NOW())
                """)
                .setParameter(1, id).setParameter(2, request.sectionKey().trim())
                .setParameter(3, request.title().trim())
                .setParameter(4, request.sectionType().trim().toUpperCase(Locale.ROOT))
                .setParameter(5, request.displayOrder() == null ? 0 : request.displayOrder())
                .setParameter(6, timestamp(request.startsAt())).setParameter(7, timestamp(request.endsAt()))
                .setParameter(8, actorId).executeUpdate();
        return getSection(id);
    }

    @Transactional
    public SectionResponse updateSection(UUID actorId, UUID sectionId, SectionRequest request) {
        getSection(sectionId);
        validateSection(request);
        em.createNativeQuery("""
                UPDATE homepage_sections SET section_key = ?, title = ?, section_type = ?, display_order = ?,
                    starts_at = ?, ends_at = ?, updated_at = NOW() WHERE id = ?
                """)
                .setParameter(1, request.sectionKey().trim()).setParameter(2, request.title().trim())
                .setParameter(3, request.sectionType().trim().toUpperCase(Locale.ROOT))
                .setParameter(4, request.displayOrder() == null ? 0 : request.displayOrder())
                .setParameter(5, timestamp(request.startsAt())).setParameter(6, timestamp(request.endsAt()))
                .setParameter(7, sectionId).executeUpdate();
        return getSection(sectionId);
    }

    @Transactional
    public SectionResponse setSectionActive(UUID actorId, UUID sectionId, boolean active) {
        getSection(sectionId);
        em.createNativeQuery("UPDATE homepage_sections SET active = ?, updated_at = NOW() WHERE id = ?")
                .setParameter(1, active).setParameter(2, sectionId).executeUpdate();
        return getSection(sectionId);
    }

    @Transactional(readOnly = true)
    public List<SectionResponse> listSections(boolean publicOnly) {
        String where = publicOnly
                ? " WHERE active = TRUE AND (starts_at IS NULL OR starts_at <= NOW()) AND (ends_at IS NULL OR ends_at >= NOW())"
                : "";
        List<Tuple> rows = queryTuples("SELECT * FROM homepage_sections" + where + " ORDER BY display_order, created_at");
        List<SectionResponse> result = new ArrayList<>();
        for (Tuple t : rows) {
            SectionResponse base = mapSection(t);
            result.add(withItems(base));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public SectionResponse getSection(UUID id) {
        List<Tuple> rows = queryTuples("SELECT * FROM homepage_sections WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "HOMEPAGE_SECTION_NOT_FOUND",
                    "Homepage section was not found.");
        }
        return withItems(mapSection(rows.get(0)));
    }

    @Transactional
    public SectionResponse addSectionItem(UUID actorId, UUID sectionId, SectionItemRequest request) {
        getSection(sectionId);
        if (request == null || (request.productId() == null && request.categoryId() == null
                && request.bannerId() == null && request.campaignId() == null && request.mediaId() == null)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Section item needs at least one product, category, banner, campaign or media reference.");
        }
        if (request.bannerId() != null) getBanner(request.bannerId());
        if (request.campaignId() != null) getCampaign(request.campaignId());
        if (request.mediaId() != null) getMedia(request.mediaId());
        UUID id = UUID.randomUUID();
        em.createNativeQuery("""
                INSERT INTO homepage_section_items (id, section_id, product_id, category_id, banner_id,
                    campaign_id, media_id, display_order, active, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, TRUE, NOW())
                """)
                .setParameter(1, id).setParameter(2, sectionId).setParameter(3, request.productId())
                .setParameter(4, request.categoryId()).setParameter(5, request.bannerId())
                .setParameter(6, request.campaignId()).setParameter(7, request.mediaId())
                .setParameter(8, request.displayOrder() == null ? 0 : request.displayOrder()).executeUpdate();
        return getSection(sectionId);
    }

    @Transactional
    public SectionResponse removeSectionItem(UUID actorId, UUID sectionId, UUID itemId) {
        getSection(sectionId);
        int deleted = em.createNativeQuery("DELETE FROM homepage_section_items WHERE id = ? AND section_id = ?")
                .setParameter(1, itemId).setParameter(2, sectionId).executeUpdate();
        if (deleted == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "SECTION_ITEM_NOT_FOUND", "Section item was not found.");
        }
        return getSection(sectionId);
    }

    @Transactional
    public SectionResponse setSectionItemActive(UUID actorId, UUID sectionId, UUID itemId, boolean active) {
        getSection(sectionId);
        int updated = em.createNativeQuery("UPDATE homepage_section_items SET active = ? WHERE id = ? AND section_id = ?")
                .setParameter(1, active).setParameter(2, itemId).setParameter(3, sectionId).executeUpdate();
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
                if (!item.active()) continue;
                if (item.bannerId() != null && !bannerActiveNow(item.bannerId())) continue;
                if (item.campaignId() != null && !campaignActiveNow(item.campaignId())) continue;
                visible.add(item);
            }
            rendered.add(new SectionResponse(section.id(), section.sectionKey(), section.title(),
                    section.sectionType(), section.displayOrder(), section.startsAt(), section.endsAt(),
                    section.active(), section.createdBy(), section.createdAt(), section.updatedAt(), visible));
        }
        return rendered;
    }

    private SectionResponse withItems(SectionResponse section) {
        List<Tuple> rows = queryTuples("SELECT * FROM homepage_section_items WHERE section_id = ? ORDER BY display_order, created_at",
                section.id());
        List<SectionItemResponse> items = new ArrayList<>();
        for (Tuple t : rows) {
            items.add(new SectionItemResponse(t.get("id", UUID.class), t.get("product_id", UUID.class),
                    t.get("category_id", UUID.class), t.get("banner_id", UUID.class),
                    t.get("campaign_id", UUID.class), t.get("media_id", UUID.class),
                    ((Number) t.get("display_order")).intValue(), Boolean.TRUE.equals(t.get("active"))));
        }
        return new SectionResponse(section.id(), section.sectionKey(), section.title(), section.sectionType(),
                section.displayOrder(), section.startsAt(), section.endsAt(), section.active(),
                section.createdBy(), section.createdAt(), section.updatedAt(), items);
    }

    private boolean bannerActiveNow(UUID bannerId) {
        Long count = singleLong("""
                SELECT COUNT(*) FROM banners WHERE id = ? AND active = TRUE
                  AND (starts_at IS NULL OR starts_at <= NOW()) AND (ends_at IS NULL OR ends_at >= NOW())
                """, bannerId);
        return count != null && count > 0;
    }

    private boolean campaignActiveNow(UUID campaignId) {
        Long count = singleLong("""
                SELECT COUNT(*) FROM campaigns WHERE id = ? AND active = TRUE
                  AND (starts_at IS NULL OR starts_at <= NOW()) AND (ends_at IS NULL OR ends_at >= NOW())
                """, campaignId);
        return count != null && count > 0;
    }

    private int countReferences(UUID mediaId) {
        Integer count = singleInt("""
                SELECT (SELECT COUNT(*) FROM banners WHERE image_media_id = ?)
                     + (SELECT COUNT(*) FROM homepage_section_items WHERE media_id = ?)
                     + (SELECT COUNT(*) FROM selling_request_attachments a JOIN media_assets m ON m.storage_key = a.storage_key WHERE m.id = ?)
                """, mediaId, mediaId, mediaId);
        return count == null ? 0 : count;
    }

    private MediaRow loadMediaRow(UUID mediaId) {
        List<MediaRow> rows = queryMediaRows("SELECT * FROM media_assets WHERE id = ?", mediaId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "MEDIA_NOT_FOUND", "Media asset was not found.");
        }
        return rows.get(0);
    }

    private List<MediaRow> queryMediaRows(String sql, Object... params) {
        List<Tuple> rows = queryTuples(sql, params);
        List<MediaRow> result = new ArrayList<>();
        for (Tuple t : rows) result.add(mapMediaRow(t));
        return result;
    }

    private MediaRow mapMediaRow(Tuple t) {
        return new MediaRow(t.get("id", UUID.class), t.get("storage_key", String.class),
                t.get("original_filename", String.class), t.get("content_type", String.class),
                t.get("size_bytes") instanceof Number n ? n.longValue() : 0L,
                t.get("title", String.class), t.get("alt_text", String.class), t.get("category", String.class),
                t.get("visibility", String.class), t.get("storage_bucket", String.class),
                t.get("metadata", String.class),
                Boolean.TRUE.equals(t.get("active")), t.get("uploaded_by", UUID.class),
                toInstant(t.get("created_at")), toInstant(t.get("updated_at")));
    }

    private BannerResponse mapBanner(Tuple t) {
        UUID mediaId = t.get("image_media_id", UUID.class);
        return new BannerResponse(t.get("id", UUID.class), t.get("title", String.class), mediaId,
                "/api/v1/media/" + mediaId + "/content", t.get("target_url", String.class),
                toInstant(t.get("starts_at")), toInstant(t.get("ends_at")),
                ((Number) t.get("display_order")).intValue(), Boolean.TRUE.equals(t.get("active")),
                t.get("created_by", UUID.class), toInstant(t.get("created_at")), toInstant(t.get("updated_at")));
    }

    private CampaignResponse mapCampaign(Tuple t) {
        return new CampaignResponse(t.get("id", UUID.class), t.get("name", String.class),
                t.get("description", String.class), toInstant(t.get("starts_at")), toInstant(t.get("ends_at")),
                Boolean.TRUE.equals(t.get("active")), t.get("created_by", UUID.class),
                toInstant(t.get("created_at")), toInstant(t.get("updated_at")));
    }

    private SectionResponse mapSection(Tuple t) {
        return new SectionResponse(t.get("id", UUID.class), t.get("section_key", String.class),
                t.get("title", String.class), t.get("section_type", String.class),
                ((Number) t.get("display_order")).intValue(), toInstant(t.get("starts_at")),
                toInstant(t.get("ends_at")), Boolean.TRUE.equals(t.get("active")),
                t.get("created_by", UUID.class), toInstant(t.get("created_at")),
                toInstant(t.get("updated_at")), List.of());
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
        if (isBlank(value)) return null;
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

    private Instant toInstant(Object value) {
        if (value == null) return null;
        if (value instanceof Instant i) return i;
        if (value instanceof Timestamp ts) return ts.toInstant();
        if (value instanceof OffsetDateTime odt) return odt.toInstant();
        return null;
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private long singleLong(String sql, Object... params) {
        Query q = em.createNativeQuery(sql);
        for (int i = 0; i < params.length; i++) q.setParameter(i + 1, params[i]);
        Object c = q.getSingleResult();
        return c == null ? 0L : ((Number) c).longValue();
    }

    private int singleInt(String sql, Object... params) {
        Query q = em.createNativeQuery(sql);
        for (int i = 0; i < params.length; i++) q.setParameter(i + 1, params[i]);
        Object c = q.getSingleResult();
        return c == null ? 0 : ((Number) c).intValue();
    }

    @SuppressWarnings("unchecked")
    private List<Tuple> queryTuples(String sql, Object... params) {
        Query q = em.createNativeQuery(sql, Tuple.class);
        for (int i = 0; i < params.length; i++) q.setParameter(i + 1, params[i]);
        return q.getResultList();
    }

    @SuppressWarnings("unchecked")
    private List<String> queryStringList(String sql, Object... params) {
        Query q = em.createNativeQuery(sql);
        for (int i = 0; i < params.length; i++) q.setParameter(i + 1, params[i]);
        List<Object> rows = q.getResultList();
        List<String> result = new ArrayList<>();
        for (Object o : rows) {
            if (o instanceof String s) result.add(s);
            else if (o instanceof Object[] arr && arr.length > 0 && arr[0] instanceof String s) result.add(s);
        }
        return result;
    }

    private record MediaRow(UUID id, String storageKey, String originalFilename, String contentType, long sizeBytes,
                            String title, String altText, String category, String visibility, String storageBucket,
                            String metadata, boolean active, UUID uploadedBy, Instant createdAt, Instant updatedAt) {
    }
}
