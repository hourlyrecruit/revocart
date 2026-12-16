package com.revocart.operations.controller;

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

@RestController
public class MediaContentController {

    private final MediaContentService service;

    public MediaContentController(MediaContentService service) {
        this.service = service;
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping(value = "/api/v1/admin/media", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<MediaContentService.MediaResponse> upload(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam MultipartFile file,
            @RequestParam(required = false) String title,
            @RequestParam(required = false) String altText,
            @RequestParam(required = false) String category,
            @RequestParam(required = false, defaultValue = "PUBLIC") String visibility) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.uploadMedia(actor(jwt), file,
                title, altText, category, visibility));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/media")
    public ResponseEntity<Map<String, Object>> list(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String visibility,
            @RequestParam(required = false) String category,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.listMedia(query, visibility, category, page, size));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/media/{id}")
    public ResponseEntity<MediaContentService.MediaResponse> get(@PathVariable UUID id) {
        return ResponseEntity.ok(service.getMedia(id));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/api/v1/admin/media/{id}")
    public ResponseEntity<MediaContentService.MediaResponse> updateMetadata(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestBody MediaContentService.MediaMetadataRequest request) {
        return ResponseEntity.ok(service.updateMediaMetadata(actor(jwt), id, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PatchMapping("/api/v1/admin/media/{id}/active")
    public ResponseEntity<MediaContentService.MediaResponse> setActive(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(service.setMediaActive(actor(jwt), id, Boolean.TRUE.equals(body.get("active"))));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/api/v1/admin/media/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        service.deleteMedia(actor(jwt), id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/v1/media/{id}/content")
    public ResponseEntity<Resource> content(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        boolean admin = jwt != null && jwt.getClaimAsStringList("roles") != null
                && jwt.getClaimAsStringList("roles").contains("ADMIN");
        UUID userId = jwt == null ? null : parseUuid(jwt.getSubject());
        MediaContentService.MediaDownload download = service.loadMediaContent(id, userId, admin);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(download.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(download.filename() == null ? "media" : download.filename()).build().toString())
                .body(download.resource());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/homepage/banners")
    public ResponseEntity<List<MediaContentService.BannerResponse>> adminBanners() {
        return ResponseEntity.ok(service.listBanners(false));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/homepage/banners")
    public ResponseEntity<MediaContentService.BannerResponse> createBanner(
            @AuthenticationPrincipal Jwt jwt, @RequestBody MediaContentService.BannerRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createBanner(actor(jwt), request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/api/v1/admin/homepage/banners/{id}")
    public ResponseEntity<MediaContentService.BannerResponse> updateBanner(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestBody MediaContentService.BannerRequest request) {
        return ResponseEntity.ok(service.updateBanner(actor(jwt), id, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PatchMapping("/api/v1/admin/homepage/banners/{id}/active")
    public ResponseEntity<MediaContentService.BannerResponse> setBannerActive(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(service.setBannerActive(actor(jwt), id, Boolean.TRUE.equals(body.get("active"))));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/homepage/campaigns")
    public ResponseEntity<List<MediaContentService.CampaignResponse>> adminCampaigns() {
        return ResponseEntity.ok(service.listCampaigns(false));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/homepage/campaigns")
    public ResponseEntity<MediaContentService.CampaignResponse> createCampaign(
            @AuthenticationPrincipal Jwt jwt, @RequestBody MediaContentService.CampaignRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createCampaign(actor(jwt), request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/api/v1/admin/homepage/campaigns/{id}")
    public ResponseEntity<MediaContentService.CampaignResponse> updateCampaign(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestBody MediaContentService.CampaignRequest request) {
        return ResponseEntity.ok(service.updateCampaign(actor(jwt), id, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PatchMapping("/api/v1/admin/homepage/campaigns/{id}/active")
    public ResponseEntity<MediaContentService.CampaignResponse> setCampaignActive(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(service.setCampaignActive(actor(jwt), id, Boolean.TRUE.equals(body.get("active"))));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/homepage/sections")
    public ResponseEntity<List<MediaContentService.SectionResponse>> adminSections() {
        return ResponseEntity.ok(service.listSections(false));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/homepage/sections")
    public ResponseEntity<MediaContentService.SectionResponse> createSection(
            @AuthenticationPrincipal Jwt jwt, @RequestBody MediaContentService.SectionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createSection(actor(jwt), request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/api/v1/admin/homepage/sections/{id}")
    public ResponseEntity<MediaContentService.SectionResponse> updateSection(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestBody MediaContentService.SectionRequest request) {
        return ResponseEntity.ok(service.updateSection(actor(jwt), id, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PatchMapping("/api/v1/admin/homepage/sections/{id}/active")
    public ResponseEntity<MediaContentService.SectionResponse> setSectionActive(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(service.setSectionActive(actor(jwt), id, Boolean.TRUE.equals(body.get("active"))));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/homepage/sections/{id}/items")
    public ResponseEntity<MediaContentService.SectionResponse> addItem(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestBody MediaContentService.SectionItemRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.addSectionItem(actor(jwt), id, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/api/v1/admin/homepage/sections/{sectionId}/items/{itemId}")
    public ResponseEntity<MediaContentService.SectionResponse> removeItem(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID sectionId, @PathVariable UUID itemId) {
        return ResponseEntity.ok(service.removeSectionItem(actor(jwt), sectionId, itemId));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PatchMapping("/api/v1/admin/homepage/sections/{sectionId}/items/{itemId}/active")
    public ResponseEntity<MediaContentService.SectionResponse> setItemActive(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID sectionId, @PathVariable UUID itemId,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(service.setSectionItemActive(actor(jwt), sectionId, itemId,
                Boolean.TRUE.equals(body.get("active"))));
    }

    @GetMapping("/api/v1/homepage")
    public ResponseEntity<List<MediaContentService.SectionResponse>> publicHomepage() {
        return ResponseEntity.ok(service.publicHomepage());
    }

    @GetMapping("/api/v1/homepage/banners")
    public ResponseEntity<List<MediaContentService.BannerResponse>> publicBanners() {
        return ResponseEntity.ok(service.listBanners(true));
    }

    @GetMapping("/api/v1/homepage/campaigns")
    public ResponseEntity<List<MediaContentService.CampaignResponse>> publicCampaigns() {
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
