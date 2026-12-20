package com.mistakebook.service;

import com.mistakebook.config.StorageProperties;
import com.mistakebook.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileStorageServiceTest {

    private static final byte[] PNG_MAGIC = new byte[]{
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0
    };

    @TempDir
    Path tempDir;

    private FileStorageService storage;

    @BeforeEach
    void setUp() {
        StorageProperties props = new StorageProperties();
        props.setUploadDir(tempDir.toString());
        storage = new FileStorageService(props);
    }

    @Test
    void store_shouldAcceptPngByMagicBytes() {
        MockMultipartFile file = new MockMultipartFile("file", "x.png", "image/png", PNG_MAGIC);

        FileStorageService.StoredFile stored = storage.store(file);

        assertTrue(stored.filename().endsWith(".png"));
        assertEquals("/uploads/" + stored.filename(), stored.url());
        assertTrue(Files.exists(tempDir.resolve(stored.filename())));
    }

    @Test
    void store_shouldRejectSvgDisguisedAsImage() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "x.png", "image/png", "<svg onload=alert(1)>".getBytes());

        BusinessException ex = assertThrows(BusinessException.class, () -> storage.store(file));

        assertEquals(400, ex.getCode());
    }

    @Test
    void deleteByUrl_shouldRemoveFile() {
        MockMultipartFile file = new MockMultipartFile("file", "x.png", "image/png", PNG_MAGIC);
        FileStorageService.StoredFile stored = storage.store(file);

        storage.deleteByUrl(stored.url());

        assertFalse(Files.exists(tempDir.resolve(stored.filename())));
    }

    @Test
    void resolveExisting_shouldRejectPathTraversal() {
        assertNull(storage.resolveExisting("../application.yml"));
        assertNull(storage.resolveExisting("not-exist.png"));
    }

    @Test
    void resolveExisting_shouldResolveStoredFile() {
        MockMultipartFile file = new MockMultipartFile("file", "x.png", "image/png", PNG_MAGIC);
        FileStorageService.StoredFile stored = storage.store(file);

        assertNotNull(storage.resolveExisting(stored.filename()));
    }
}
