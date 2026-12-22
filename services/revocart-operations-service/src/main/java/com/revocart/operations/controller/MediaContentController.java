package com.revocart.operations.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.operations.dto.request.BannerRequest;
import com.revocart.operations.dto.request.CampaignRequest;
import com.revocart.operations.dto.request.MediaMetadataRequest;
import com.revocart.operations.dto.request.SectionItemRequest;
import com.revocart.operations.dto.request.SectionRequest;
import com.revocart.operations.dto.response.BannerResponse;
import com.revocart.operations.dto.response.CampaignResponse;
import com.revocart.operations.dto.response.MediaDownload;
import com.revocart.operations.dto.response.MediaResponse;
import com.revocart.operations.dto.response.SectionResponse;

import com.revocart.operations.service.MediaContentService;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Tag(name = "09 - Media Content", description = "Manages Media Content operations for this service.")
@RestController
public class MediaContentController {

    private final MediaContentService service;

    public MediaContentController(MediaContentService service) {
        this.service = service;
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Upload")
    @PostMapping(value = "/api/v1/admin/media", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<MediaResponse> upload(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam MultipartFile file,
            @RequestParam(required = false) String title,
            @RequestParam(required = false) String altText,
            @RequestParam(required = false) String category,
            @RequestParam(required = false, defaultValue = "PUBLIC") String visibility) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.uploadMedia(actor(jwt), file,
                title, altText, category, visibility));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @GetMapping("/api/v1/admin/media")
    public ResponseEntity<Map<String, Object>> list(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String visibility,
            @RequestParam(required = false) String category,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.listMedia(query, visibility, category, page, size));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Get")
    @GetMapping("/api/v1/admin/media/{id}")
    public ResponseEntity<MediaResponse> get(@PathVariable UUID id) {
        return ResponseEntity.ok(service.getMedia(id));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Update metadata")
    @PutMapping("/api/v1/admin/media/{id}")
    public ResponseEntity<MediaResponse> updateMetadata(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestBody MediaMetadataRequest request) {
        return ResponseEntity.ok(service.updateMediaMetadata(actor(jwt), id, request));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Set active")
    @PatchMapping("/api/v1/admin/media/{id}/active")
    public ResponseEntity<MediaResponse> setActive(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(service.setMediaActive(actor(jwt), id, Boolean.TRUE.equals(body.get("active"))));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Delete")
    @DeleteMapping("/api/v1/admin/media/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        service.deleteMedia(actor(jwt), id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Content")
    @GetMapping("/api/v1/media/{id}/content")
    public ResponseEntity<Resource> content(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        boolean admin = jwt != null && jwt.getClaimAsStringList("roles") != null
                && jwt.getClaimAsStringList("roles").contains("ADMIN");
        UUID userId = jwt == null ? null : parseUuid(jwt.getSubject());
        MediaDownload download = service.loadMediaContent(id, userId, admin);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(download.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(download.filename() == null ? "media" : download.filename()).build().toString())
                .body(download.resource());
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Admin banners")
    @GetMapping("/api/v1/admin/homepage/banners")
    public ResponseEntity<List<BannerResponse>> adminBanners() {
        return ResponseEntity.ok(service.listBanners(false));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Create banner")
    @PostMapping("/api/v1/admin/homepage/banners")
    public ResponseEntity<BannerResponse> createBanner(
            @AuthenticationPrincipal Jwt jwt, @RequestBody BannerRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createBanner(actor(jwt), request));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Update banner")
    @PutMapping("/api/v1/admin/homepage/banners/{id}")
    public ResponseEntity<BannerResponse> updateBanner(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestBody BannerRequest request) {
        return ResponseEntity.ok(service.updateBanner(actor(jwt), id, request));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Set banner active")
    @PatchMapping("/api/v1/admin/homepage/banners/{id}/active")
    public ResponseEntity<BannerResponse> setBannerActive(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(service.setBannerActive(actor(jwt), id, Boolean.TRUE.equals(body.get("active"))));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Admin campaigns")
    @GetMapping("/api/v1/admin/homepage/campaigns")
    public ResponseEntity<List<CampaignResponse>> adminCampaigns() {
        return ResponseEntity.ok(service.listCampaigns(false));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Create campaign")
    @PostMapping("/api/v1/admin/homepage/campaigns")
    public ResponseEntity<CampaignResponse> createCampaign(
            @AuthenticationPrincipal Jwt jwt, @RequestBody CampaignRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createCampaign(actor(jwt), request));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Update campaign")
    @PutMapping("/api/v1/admin/homepage/campaigns/{id}")
    public ResponseEntity<CampaignResponse> updateCampaign(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestBody CampaignRequest request) {
        return ResponseEntity.ok(service.updateCampaign(actor(jwt), id, request));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Set campaign active")
    @PatchMapping("/api/v1/admin/homepage/campaigns/{id}/active")
    public ResponseEntity<CampaignResponse> setCampaignActive(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(service.setCampaignActive(actor(jwt), id, Boolean.TRUE.equals(body.get("active"))));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Admin sections")
    @GetMapping("/api/v1/admin/homepage/sections")
    public ResponseEntity<List<SectionResponse>> adminSections() {
        return ResponseEntity.ok(service.listSections(false));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Create section")
    @PostMapping("/api/v1/admin/homepage/sections")
    public ResponseEntity<SectionResponse> createSection(
            @AuthenticationPrincipal Jwt jwt, @RequestBody SectionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createSection(actor(jwt), request));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Update section")
    @PutMapping("/api/v1/admin/homepage/sections/{id}")
    public ResponseEntity<SectionResponse> updateSection(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestBody SectionRequest request) {
        return ResponseEntity.ok(service.updateSection(actor(jwt), id, request));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Set section active")
    @PatchMapping("/api/v1/admin/homepage/sections/{id}/active")
    public ResponseEntity<SectionResponse> setSectionActive(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(service.setSectionActive(actor(jwt), id, Boolean.TRUE.equals(body.get("active"))));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Add item")
    @PostMapping("/api/v1/admin/homepage/sections/{id}/items")
    public ResponseEntity<SectionResponse> addItem(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestBody SectionItemRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.addSectionItem(actor(jwt), id, request));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Remove item")
    @DeleteMapping("/api/v1/admin/homepage/sections/{sectionId}/items/{itemId}")
    public ResponseEntity<SectionResponse> removeItem(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID sectionId, @PathVariable UUID itemId) {
        return ResponseEntity.ok(service.removeSectionItem(actor(jwt), sectionId, itemId));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Set item active")
    @PatchMapping("/api/v1/admin/homepage/sections/{sectionId}/items/{itemId}/active")
    public ResponseEntity<SectionResponse> setItemActive(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID sectionId, @PathVariable UUID itemId,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(service.setSectionItemActive(actor(jwt), sectionId, itemId,
                Boolean.TRUE.equals(body.get("active"))));
    }

    @Operation(summary = "Public homepage")
    @GetMapping("/api/v1/homepage")
    public ResponseEntity<List<SectionResponse>> publicHomepage() {
        return ResponseEntity.ok(service.publicHomepage());
    }

    @Operation(summary = "Public banners")
    @GetMapping("/api/v1/homepage/banners")
    public ResponseEntity<List<BannerResponse>> publicBanners() {
        return ResponseEntity.ok(service.listBanners(true));
    }

    @Operation(summary = "Public campaigns")
    @GetMapping("/api/v1/homepage/campaigns")
    public ResponseEntity<List<CampaignResponse>> publicCampaigns() {
        return ResponseEntity.ok(service.listCampaigns(true));
    }

    private UUID actor(Jwt jwt) {
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private UUID parseUuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
