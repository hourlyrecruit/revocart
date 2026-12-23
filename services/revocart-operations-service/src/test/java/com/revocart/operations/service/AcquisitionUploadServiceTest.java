package com.revocart.operations.service;

import com.revocart.operations.dto.response.StoredFile;
import com.revocart.operations.exception.ApiException;
import com.revocart.operations.storage.StorageService;
import com.revocart.operations.storage.StorageVisibility;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AcquisitionUploadServiceTest {

    @Mock
    private StorageService storageService;

    @Test
    void publicUploadRoutesToPublicBucket() throws Exception {
        MultipartFile file = imageFile("catalogue.png", 4L);
        when(storageService.bucketName(StorageVisibility.PUBLIC)).thenReturn("revocart-public");
        AcquisitionUploadService service = new AcquisitionUploadService(storageService);

        StoredFile stored = service.store(file, StorageVisibility.PUBLIC);

        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        verify(storageService).store(eq(StorageVisibility.PUBLIC), key.capture(),
                any(InputStream.class), eq(4L), eq("image/png"));
        assertThat(key.getValue()).endsWith(".png");
        assertThat(stored.visibility()).isEqualTo(StorageVisibility.PUBLIC);
        assertThat(stored.bucket()).isEqualTo("revocart-public");
        assertThat(stored.storageKey()).isEqualTo(key.getValue());
    }

    @Test
    void privateUploadRoutesToPrivateBucket() throws Exception {
        MultipartFile file = imageFile("acquisition.jpg", 4L);
        when(storageService.bucketName(StorageVisibility.PRIVATE)).thenReturn("revocart-private");
        AcquisitionUploadService service = new AcquisitionUploadService(storageService);

        StoredFile stored = service.store(file, StorageVisibility.PRIVATE);

        verify(storageService).store(eq(StorageVisibility.PRIVATE), anyString(),
                any(InputStream.class), eq(4L), eq("image/jpeg"));
        assertThat(stored.visibility()).isEqualTo(StorageVisibility.PRIVATE);
        assertThat(stored.bucket()).isEqualTo("revocart-private");
    }

    @Test
    void legacyStoreDefaultsToPrivateVisibility() throws Exception {
        MultipartFile file = imageFile("legacy.jpg", 4L);
        when(storageService.bucketName(StorageVisibility.PRIVATE)).thenReturn("revocart-private");
        AcquisitionUploadService service = new AcquisitionUploadService(storageService);

        StoredFile stored = service.store(file);

        verify(storageService).store(eq(StorageVisibility.PRIVATE), anyString(),
                any(InputStream.class), eq(4L), eq("image/jpeg"));
        assertThat(stored.visibility()).isEqualTo(StorageVisibility.PRIVATE);
    }

    @Test
    void failedUploadCleansUpFromTheSameBucket() throws Exception {
        MultipartFile file = imageFile("broken.png", 4L);
        when(storageService.bucketName(StorageVisibility.PUBLIC)).thenReturn("revocart-public");
        doAnswer(invocation -> {
            throw new IOException("storage down");
        }).when(storageService).store(eq(StorageVisibility.PUBLIC), anyString(),
                any(InputStream.class), anyLong(), anyString());
        AcquisitionUploadService service = new AcquisitionUploadService(storageService);

        assertThatThrownBy(() -> service.store(file, StorageVisibility.PUBLIC))
                .isInstanceOf(ApiException.class)
                .hasMessage("Unable to store the uploaded file. Please try again.");

        ArgumentCaptor<String> storedKey = ArgumentCaptor.forClass(String.class);
        verify(storageService).store(eq(StorageVisibility.PUBLIC), storedKey.capture(),
                any(InputStream.class), eq(4L), eq("image/png"));
        ArgumentCaptor<String> deletedKey = ArgumentCaptor.forClass(String.class);
        verify(storageService).delete(eq(StorageVisibility.PUBLIC), deletedKey.capture(),
                eq("revocart-public"));
        assertThat(deletedKey.getValue()).isEqualTo(storedKey.getValue());
    }

    @Test
    void visibilityParsingDefaultsAndNormalizes() {
        assertThat(StorageVisibility.from("public")).isEqualTo(StorageVisibility.PUBLIC);
        assertThat(StorageVisibility.from("PRIVATE")).isEqualTo(StorageVisibility.PRIVATE);
        assertThat(StorageVisibility.from(null)).isEqualTo(StorageVisibility.PRIVATE);
        List<StorageVisibility> values = List.of(StorageVisibility.values());
        assertThat(values).containsExactly(StorageVisibility.PUBLIC, StorageVisibility.PRIVATE);
    }

    private static MultipartFile imageFile(String name, long size) throws IOException {
        MultipartFile file = mock(MultipartFile.class);
        when(file.isEmpty()).thenReturn(false);
        when(file.getSize()).thenReturn(size);
        when(file.getOriginalFilename()).thenReturn(name);
        when(file.getContentType()).thenReturn(name.endsWith(".png") ? "image/png" : "image/jpeg");
        when(file.getInputStream()).thenReturn(new ByteArrayInputStream("data".getBytes()));
        return file;
    }
}
