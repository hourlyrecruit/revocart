package com.revocart.operations.service.impl;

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

import com.revocart.operations.repository.MediaContentRepository;
import com.revocart.operations.service.MediaContentService;
import org.springframework.stereotype.Service;

@Service
public class MediaContentServiceImpl implements MediaContentService {

    private final MediaContentRepository repository;

    public MediaContentServiceImpl(MediaContentRepository repository) {
        this.repository = repository;
    }

    @Override
    public MediaResponse uploadMedia(UUID actorId, MultipartFile file, String title, String altText,
                                         String category, String visibility) {
            return repository.uploadMedia(actorId, file, title, altText, category, visibility);
        }

    @Override
    public MediaResponse updateMediaMetadata(UUID actorId, UUID mediaId, MediaMetadataRequest request) {
            return repository.updateMediaMetadata(actorId, mediaId, request);
        }

    @Override
    public MediaResponse setMediaActive(UUID actorId, UUID mediaId, boolean active) {
            return repository.setMediaActive(actorId, mediaId, active);
        }

    @Override
    public void deleteMedia(UUID actorId, UUID mediaId) {
            repository.deleteMedia(actorId, mediaId);
        }

    @Override
    public Map<String, Object> listMedia(String query, String visibility, String category, int page, int size) {
            return repository.listMedia(query, visibility, category, page, size);
        }

    @Override
    public MediaResponse getMedia(UUID mediaId) {
            return repository.getMedia(mediaId);
        }

    @Override
    public MediaDownload loadMediaContent(UUID mediaId, UUID authenticatedUserId, boolean admin) {
            return repository.loadMediaContent(mediaId, authenticatedUserId, admin);
        }

    @Override
    public BannerResponse createBanner(UUID actorId, BannerRequest request) {
            return repository.createBanner(actorId, request);
        }

    @Override
    public BannerResponse updateBanner(UUID actorId, UUID bannerId, BannerRequest request) {
            return repository.updateBanner(actorId, bannerId, request);
        }

    @Override
    public BannerResponse setBannerActive(UUID actorId, UUID bannerId, boolean active) {
            return repository.setBannerActive(actorId, bannerId, active);
        }

    @Override
    public List<BannerResponse> listBanners(boolean publicOnly) {
            return repository.listBanners(publicOnly);
        }

    @Override
    public BannerResponse getBanner(UUID id) {
            return repository.getBanner(id);
        }

    @Override
    public CampaignResponse createCampaign(UUID actorId, CampaignRequest request) {
            return repository.createCampaign(actorId, request);
        }

    @Override
    public CampaignResponse updateCampaign(UUID actorId, UUID campaignId, CampaignRequest request) {
            return repository.updateCampaign(actorId, campaignId, request);
        }

    @Override
    public CampaignResponse setCampaignActive(UUID actorId, UUID campaignId, boolean active) {
            return repository.setCampaignActive(actorId, campaignId, active);
        }

    @Override
    public List<CampaignResponse> listCampaigns(boolean publicOnly) {
            return repository.listCampaigns(publicOnly);
        }

    @Override
    public CampaignResponse getCampaign(UUID id) {
            return repository.getCampaign(id);
        }

    @Override
    public SectionResponse createSection(UUID actorId, SectionRequest request) {
            return repository.createSection(actorId, request);
        }

    @Override
    public SectionResponse updateSection(UUID actorId, UUID sectionId, SectionRequest request) {
            return repository.updateSection(actorId, sectionId, request);
        }

    @Override
    public SectionResponse setSectionActive(UUID actorId, UUID sectionId, boolean active) {
            return repository.setSectionActive(actorId, sectionId, active);
        }

    @Override
    public List<SectionResponse> listSections(boolean publicOnly) {
            return repository.listSections(publicOnly);
        }

    @Override
    public SectionResponse getSection(UUID id) {
            return repository.getSection(id);
        }

    @Override
    public SectionResponse addSectionItem(UUID actorId, UUID sectionId, SectionItemRequest request) {
            return repository.addSectionItem(actorId, sectionId, request);
        }

    @Override
    public SectionResponse removeSectionItem(UUID actorId, UUID sectionId, UUID itemId) {
            return repository.removeSectionItem(actorId, sectionId, itemId);
        }

    @Override
    public SectionResponse setSectionItemActive(UUID actorId, UUID sectionId, UUID itemId, boolean active) {
            return repository.setSectionItemActive(actorId, sectionId, itemId, active);
        }

    @Override
    public List<SectionResponse> publicHomepage() {
            return repository.publicHomepage();
        }

}
