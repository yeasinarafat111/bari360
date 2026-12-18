package com.southpawn.bari360.technician;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

class LocalDiskEvidenceStorageTest {

    static final byte[] PNG = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00};
    static final byte[] JPEG = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00};
    static final byte[] WEBP = new byte[]{'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'};

    @Test
    void storesValidImagesWithRandomNamesAndLoadsThem(@TempDir Path dir) {
        LocalDiskEvidenceStorage storage = new LocalDiskEvidenceStorage(dir.toString());
        var storedPng = storage.store(new MockMultipartFile("f", "my-nid.png", "image/png", PNG));
        var storedJpg = storage.store(new MockMultipartFile("f", "selfie.jpg", "image/jpeg", JPEG));
        var storedWebp = storage.store(new MockMultipartFile("f", "gauge.webp", "image/webp", WEBP));

        assertTrue(storedPng.storageKey().endsWith(".png"));
        assertFalse(storedPng.storageKey().contains("my-nid"));
        assertTrue(storage.load(storedPng.storageKey()).isPresent());
        assertTrue(storage.load(storedJpg.storageKey()).isPresent());
        assertTrue(storage.load(storedWebp.storageKey()).isPresent());
    }

    @Test
    void rejectsNonImagesSpoofedMimeOversizeAndPathTraversal(@TempDir Path dir) {
        LocalDiskEvidenceStorage storage = new LocalDiskEvidenceStorage(dir.toString());

        assertThrows(IllegalArgumentException.class, () ->
                storage.store(new MockMultipartFile("f", "doc.pdf", "application/pdf", "%PDF-1.4".getBytes())));
        assertThrows(IllegalArgumentException.class, () ->
                storage.store(new MockMultipartFile("f", "fake.png", "image/png", "not-a-png".getBytes())));

        byte[] tooBig = new byte[(int) LocalDiskEvidenceStorage.MAX_BYTES + 1];
        tooBig[0] = (byte) 0xFF;
        tooBig[1] = (byte) 0xD8;
        tooBig[2] = (byte) 0xFF;
        assertThrows(IllegalArgumentException.class, () ->
                storage.store(new MockMultipartFile("f", "huge.jpg", "image/jpeg", tooBig)));

        assertTrue(storage.load("../secret.txt").isEmpty());
        assertTrue(storage.load("/etc/passwd").isEmpty());
    }
}
