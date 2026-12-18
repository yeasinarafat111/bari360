package com.southpawn.bari360.technician;

import java.util.Optional;
import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

/** Stores and loads uploaded evidence images outside static web resources. */
public interface EvidenceStorage {

    record StoredFile(String storageKey, String contentType, long sizeBytes) {}

    /** Validates and stores an image (jpeg/png/webp, max 5 MB). Throws IllegalArgumentException if invalid. */
    StoredFile store(MultipartFile file);

    /** Loads a previously stored file if it exists on disk. */
    Optional<Resource> load(String storageKey);

    /** Best-effort delete; never throws. */
    void deleteQuietly(String storageKey);
}
