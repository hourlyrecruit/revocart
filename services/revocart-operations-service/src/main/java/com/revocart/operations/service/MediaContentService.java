package com.revocart.operations.service;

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

public interface MediaContentService {

    public MediaResponse uploadMedia(UUID actorId, MultipartFile file, String title, String altText,
                                         String category, String visibility);

    public MediaResponse updateMediaMetadata(UUID actorId, UUID mediaId, MediaMetadataRequest request);

    public MediaResponse setMediaActive(UUID actorId, UUID mediaId, boolean active);

    public void deleteMedia(UUID actorId, UUID mediaId);

    public Map<String, Object> listMedia(String query, String visibility, String category, int page, int size);

    public MediaResponse getMedia(UUID mediaId);

    public MediaDownload loadMediaContent(UUID mediaId, UUID authenticatedUserId, boolean admin);

    public BannerResponse createBanner(UUID actorId, BannerRequest request);

    public BannerResponse updateBanner(UUID actorId, UUID bannerId, BannerRequest request);

    public BannerResponse setBannerActive(UUID actorId, UUID bannerId, boolean active);

    public List<BannerResponse> listBanners(boolean publicOnly);

    public BannerResponse getBanner(UUID id);

    public CampaignResponse createCampaign(UUID actorId, CampaignRequest request);

    public CampaignResponse updateCampaign(UUID actorId, UUID campaignId, CampaignRequest request);

    public CampaignResponse setCampaignActive(UUID actorId, UUID campaignId, boolean active);

    public List<CampaignResponse> listCampaigns(boolean publicOnly);

    public CampaignResponse getCampaign(UUID id);

    public SectionResponse createSection(UUID actorId, SectionRequest request);

    public SectionResponse updateSection(UUID actorId, UUID sectionId, SectionRequest request);

    public SectionResponse setSectionActive(UUID actorId, UUID sectionId, boolean active);

    public List<SectionResponse> listSections(boolean publicOnly);

    public SectionResponse getSection(UUID id);

    public SectionResponse addSectionItem(UUID actorId, UUID sectionId, SectionItemRequest request);

    public SectionResponse removeSectionItem(UUID actorId, UUID sectionId, UUID itemId);

    public SectionResponse setSectionItemActive(UUID actorId, UUID sectionId, UUID itemId, boolean active);

    public List<SectionResponse> publicHomepage();

}
