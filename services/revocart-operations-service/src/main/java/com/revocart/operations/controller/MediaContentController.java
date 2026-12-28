package com.revocart.operations.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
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

import com.revocart.operations.exception.ErrorResponse;
import com.revocart.operations.service.MediaContentService;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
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

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Media uploaded.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = MediaResponse.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_MEDIA or unsupported file.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "413", description = "FILE_TOO_LARGE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Upload", description = "PURPOSE: Uploads media. WHAT: Validates and stores the file and metadata. WHEN: When staff adds media. AUTHORIZATION: Bearer token with an operations authority.")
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

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Media page returned."),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "List media", description = "PURPOSE: Lists media. WHAT: Filters by query, visibility, and category. WHEN: When staff reviews media. AUTHORIZATION: Bearer token with an operations authority.")
    @GetMapping("/api/v1/admin/media")
    public ResponseEntity<Map<String, Object>> list(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String visibility,
            @RequestParam(required = false) String category,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.listMedia(query, visibility, category, page, size));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Media returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = MediaResponse.class))),
            @ApiResponse(responseCode = "404", description = "MEDIA_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Get", description = "PURPOSE: Gets one media item. WHAT: Loads the media metadata. WHEN: When viewing a media item. AUTHORIZATION: Bearer token with an operations authority.")
    @GetMapping("/api/v1/admin/media/{id}")
    public ResponseEntity<MediaResponse> get(@PathVariable UUID id) {
        return ResponseEntity.ok(service.getMedia(id));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Media metadata updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = MediaResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "MEDIA_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Update metadata", description = "PURPOSE: Updates media metadata. WHAT: Validates and saves title, alt text, and category. WHEN: When staff edits media details. AUTHORIZATION: Bearer token with an operations authority.")
    @PutMapping("/api/v1/admin/media/{id}")
    public ResponseEntity<MediaResponse> updateMetadata(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestBody MediaMetadataRequest request) {
        return ResponseEntity.ok(service.updateMediaMetadata(actor(jwt), id, request));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Media active state updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = MediaResponse.class))),
            @ApiResponse(responseCode = "404", description = "MEDIA_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Set active", description = "PURPOSE: Activates or deactivates media. WHAT: Updates the active flag. WHEN: When enabling or disabling media. AUTHORIZATION: Bearer token with an operations authority.")
    @PatchMapping("/api/v1/admin/media/{id}/active")
    public ResponseEntity<MediaResponse> setActive(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(service.setMediaActive(actor(jwt), id, Boolean.TRUE.equals(body.get("active"))));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Media deleted."),
            @ApiResponse(responseCode = "404", description = "MEDIA_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Delete", description = "PURPOSE: Deletes media. WHAT: Removes the media record and file. WHEN: When staff deletes media. AUTHORIZATION: Bearer token with an operations authority.")
    @DeleteMapping("/api/v1/admin/media/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        service.deleteMedia(actor(jwt), id);
        return ResponseEntity.noContent().build();
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Media content returned."),
            @ApiResponse(responseCode = "404", description = "MEDIA_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Content", description = "PURPOSE: Serves media content. WHAT: Returns the file when visibility allows. WHEN: When a client loads media. AUTHORIZATION: Public for public media; optional bearer token for restricted media.")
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

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Banners returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = BannerResponse.class))))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Admin banners", description = "PURPOSE: Lists banners for staff. WHAT: Returns all banners. WHEN: When staff manages banners. AUTHORIZATION: Bearer token with an operations authority.")
    @GetMapping("/api/v1/admin/homepage/banners")
    public ResponseEntity<List<BannerResponse>> adminBanners() {
        return ResponseEntity.ok(service.listBanners(false));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Banner created.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = BannerResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Create banner", description = "PURPOSE: Creates a homepage banner. WHAT: Validates and stores the banner. WHEN: When staff adds a banner. AUTHORIZATION: Bearer token with an operations authority.")
    @PostMapping("/api/v1/admin/homepage/banners")
    public ResponseEntity<BannerResponse> createBanner(
            @AuthenticationPrincipal Jwt jwt, @RequestBody BannerRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createBanner(actor(jwt), request));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Banner updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = BannerResponse.class))),
            @ApiResponse(responseCode = "404", description = "Banner not found.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Update banner", description = "PURPOSE: Updates a banner. WHAT: Validates and saves the banner. WHEN: When staff edits a banner. AUTHORIZATION: Bearer token with an operations authority.")
    @PutMapping("/api/v1/admin/homepage/banners/{id}")
    public ResponseEntity<BannerResponse> updateBanner(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestBody BannerRequest request) {
        return ResponseEntity.ok(service.updateBanner(actor(jwt), id, request));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Banner active state updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = BannerResponse.class))),
            @ApiResponse(responseCode = "404", description = "Banner not found.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Set banner active", description = "PURPOSE: Activates or deactivates a banner. WHAT: Updates the active flag. WHEN: When staff changes banner visibility. AUTHORIZATION: Bearer token with an operations authority.")
    @PatchMapping("/api/v1/admin/homepage/banners/{id}/active")
    public ResponseEntity<BannerResponse> setBannerActive(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(service.setBannerActive(actor(jwt), id, Boolean.TRUE.equals(body.get("active"))));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Campaigns returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = CampaignResponse.class))))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Admin campaigns", description = "PURPOSE: Lists campaigns for staff. WHAT: Returns all campaigns. WHEN: When staff manages campaigns. AUTHORIZATION: Bearer token with an operations authority.")
    @GetMapping("/api/v1/admin/homepage/campaigns")
    public ResponseEntity<List<CampaignResponse>> adminCampaigns() {
        return ResponseEntity.ok(service.listCampaigns(false));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Campaign created.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = CampaignResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Create campaign", description = "PURPOSE: Creates a homepage campaign. WHAT: Validates and stores the campaign. WHEN: When staff adds a campaign. AUTHORIZATION: Bearer token with an operations authority.")
    @PostMapping("/api/v1/admin/homepage/campaigns")
    public ResponseEntity<CampaignResponse> createCampaign(
            @AuthenticationPrincipal Jwt jwt, @RequestBody CampaignRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createCampaign(actor(jwt), request));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Campaign updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = CampaignResponse.class))),
            @ApiResponse(responseCode = "404", description = "Campaign not found.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Update campaign", description = "PURPOSE: Updates a campaign. WHAT: Validates and saves the campaign. WHEN: When staff edits a campaign. AUTHORIZATION: Bearer token with an operations authority.")
    @PutMapping("/api/v1/admin/homepage/campaigns/{id}")
    public ResponseEntity<CampaignResponse> updateCampaign(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestBody CampaignRequest request) {
        return ResponseEntity.ok(service.updateCampaign(actor(jwt), id, request));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Campaign active state updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = CampaignResponse.class))),
            @ApiResponse(responseCode = "404", description = "Campaign not found.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Set campaign active", description = "PURPOSE: Activates or deactivates a campaign. WHAT: Updates the active flag. WHEN: When staff changes campaign visibility. AUTHORIZATION: Bearer token with an operations authority.")
    @PatchMapping("/api/v1/admin/homepage/campaigns/{id}/active")
    public ResponseEntity<CampaignResponse> setCampaignActive(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(service.setCampaignActive(actor(jwt), id, Boolean.TRUE.equals(body.get("active"))));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Sections returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = SectionResponse.class))))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Admin sections", description = "PURPOSE: Lists homepage sections for staff. WHAT: Returns all sections. WHEN: When staff manages homepage sections. AUTHORIZATION: Bearer token with an operations authority.")
    @GetMapping("/api/v1/admin/homepage/sections")
    public ResponseEntity<List<SectionResponse>> adminSections() {
        return ResponseEntity.ok(service.listSections(false));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Section created.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = SectionResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Create section", description = "PURPOSE: Creates a homepage section. WHAT: Validates and stores the section. WHEN: When staff adds a section. AUTHORIZATION: Bearer token with an operations authority.")
    @PostMapping("/api/v1/admin/homepage/sections")
    public ResponseEntity<SectionResponse> createSection(
            @AuthenticationPrincipal Jwt jwt, @RequestBody SectionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createSection(actor(jwt), request));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Section updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = SectionResponse.class))),
            @ApiResponse(responseCode = "404", description = "Section not found.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Update section", description = "PURPOSE: Updates a homepage section. WHAT: Validates and saves the section. WHEN: When staff edits a section. AUTHORIZATION: Bearer token with an operations authority.")
    @PutMapping("/api/v1/admin/homepage/sections/{id}")
    public ResponseEntity<SectionResponse> updateSection(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestBody SectionRequest request) {
        return ResponseEntity.ok(service.updateSection(actor(jwt), id, request));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Section active state updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = SectionResponse.class))),
            @ApiResponse(responseCode = "404", description = "Section not found.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Set section active", description = "PURPOSE: Activates or deactivates a section. WHAT: Updates the active flag. WHEN: When staff changes section visibility. AUTHORIZATION: Bearer token with an operations authority.")
    @PatchMapping("/api/v1/admin/homepage/sections/{id}/active")
    public ResponseEntity<SectionResponse> setSectionActive(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(service.setSectionActive(actor(jwt), id, Boolean.TRUE.equals(body.get("active"))));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Section item added.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = SectionResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Section not found.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Add item", description = "PURPOSE: Adds an item to a section. WHAT: Validates and stores the item. WHEN: When staff adds content to a section. AUTHORIZATION: Bearer token with an operations authority.")
    @PostMapping("/api/v1/admin/homepage/sections/{id}/items")
    public ResponseEntity<SectionResponse> addItem(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestBody SectionItemRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.addSectionItem(actor(jwt), id, request));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Section item removed.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = SectionResponse.class))),
            @ApiResponse(responseCode = "404", description = "Section or item not found.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Remove item", description = "PURPOSE: Removes an item from a section. WHAT: Deletes the item. WHEN: When staff removes content from a section. AUTHORIZATION: Bearer token with an operations authority.")
    @DeleteMapping("/api/v1/admin/homepage/sections/{sectionId}/items/{itemId}")
    public ResponseEntity<SectionResponse> removeItem(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID sectionId, @PathVariable UUID itemId) {
        return ResponseEntity.ok(service.removeSectionItem(actor(jwt), sectionId, itemId));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Section item active state updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = SectionResponse.class))),
            @ApiResponse(responseCode = "404", description = "Section or item not found.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Set item active", description = "PURPOSE: Activates or deactivates a section item. WHAT: Updates the item active flag. WHEN: When staff changes item visibility. AUTHORIZATION: Bearer token with an operations authority.")
    @PatchMapping("/api/v1/admin/homepage/sections/{sectionId}/items/{itemId}/active")
    public ResponseEntity<SectionResponse> setItemActive(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID sectionId, @PathVariable UUID itemId,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(service.setSectionItemActive(actor(jwt), sectionId, itemId,
                Boolean.TRUE.equals(body.get("active"))));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Homepage sections returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = SectionResponse.class))))
    })
    @Operation(summary = "Public homepage", description = "PURPOSE: Serves the public homepage. WHAT: Returns active sections and items. WHEN: When a storefront loads the homepage. AUTHORIZATION: Public; a bearer token is optional.")
    @GetMapping("/api/v1/homepage")
    public ResponseEntity<List<SectionResponse>> publicHomepage() {
        return ResponseEntity.ok(service.publicHomepage());
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Banners returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = BannerResponse.class))))
    })
    @Operation(summary = "Public banners", description = "PURPOSE: Serves public banners. WHAT: Returns active banners. WHEN: When a storefront loads banners. AUTHORIZATION: Public; a bearer token is optional.")
    @GetMapping("/api/v1/homepage/banners")
    public ResponseEntity<List<BannerResponse>> publicBanners() {
        return ResponseEntity.ok(service.listBanners(true));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Campaigns returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = CampaignResponse.class))))
    })
    @Operation(summary = "Public campaigns", description = "PURPOSE: Serves public campaigns. WHAT: Returns active campaigns. WHEN: When a storefront loads campaigns. AUTHORIZATION: Public; a bearer token is optional.")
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
