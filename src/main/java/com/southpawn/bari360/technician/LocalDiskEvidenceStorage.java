package com.southpawn.bari360.technician;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/** Local disk implementation of EvidenceStorage under a configurable upload directory outside static/. */
@Component
public class LocalDiskEvidenceStorage implements EvidenceStorage {
    private static final Logger log = LoggerFactory.getLogger(LocalDiskEvidenceStorage.class);
    public static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final Map<String, String> EXT_BY_MIME = Map.of(
            "image/jpeg", ".jpg",
            "image/png", ".png",
            "image/webp", ".webp");

    private final Path root;

    public LocalDiskEvidenceStorage(@Value("${BARI360_UPLOAD_DIR:uploads}") String uploadDir) {
        String dir = (uploadDir == null || uploadDir.isBlank()) ? "uploads" : uploadDir.trim();
        this.root = Path.of(dir).toAbsolutePath().normalize();
    }

    @Override
    public StoredFile store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Please choose an image file.");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new IllegalArgumentException("Image must be 5 MB or smaller.");
        }
        String contentType = file.getContentType();
        if (contentType == null || !EXT_BY_MIME.containsKey(contentType.toLowerCase())) {
            throw new IllegalArgumentException("Only JPEG, PNG, or WebP images are allowed.");
        }
        String normalizedMime = contentType.toLowerCase();
        byte[] bytes;
        try (InputStream in = file.getInputStream()) {
            bytes = in.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException("Could not read uploaded image.", e);
        }
        if (bytes.length == 0 || bytes.length > MAX_BYTES) {
            throw new IllegalArgumentException("Image must be between 1 byte and 5 MB.");
        }
        if (!matchesMagicBytes(normalizedMime, bytes)) {
            throw new IllegalArgumentException("File contents do not match a valid JPEG, PNG, or WebP image.");
        }
        String key = UUID.randomUUID() + EXT_BY_MIME.get(normalizedMime);
        try {
            Files.createDirectories(root);
            Path target = resolveSafe(key);
            Files.write(target, bytes);
            return new StoredFile(key, normalizedMime, bytes.length);
        } catch (IOException e) {
            throw new IllegalStateException("Could not save uploaded image.", e);
        }
    }

    @Override
    public Optional<Resource> load(String storageKey) {
        if (storageKey == null || storageKey.isBlank() || storageKey.contains("..") || storageKey.contains("/")
                || storageKey.contains("\\")) {
            return Optional.empty();
        }
        try {
            Path path = resolveSafe(storageKey);
            if (!Files.isRegularFile(path)) return Optional.empty();
            Resource resource = new UrlResource(path.toUri());
            return resource.exists() && resource.isReadable() ? Optional.of(resource) : Optional.empty();
        } catch (IOException e) {
            log.warn("Failed to load evidence {}: {}", storageKey, e.getMessage());
            return Optional.empty();
        }
    }

    @Override
    public void deleteQuietly(String storageKey) {
        if (storageKey == null || storageKey.isBlank()) return;
        try {
            Files.deleteIfExists(resolveSafe(storageKey));
        } catch (Exception ignored) {
            // best-effort cleanup
        }
    }

    private Path resolveSafe(String key) {
        Path p = root.resolve(key).normalize();
        if (!p.startsWith(root)) {
            throw new IllegalArgumentException("Invalid storage key.");
        }
        return p;
    }

    static boolean matchesMagicBytes(String mime, byte[] b) {
        return switch (mime) {
            case "image/jpeg" -> b.length >= 3
                    && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
            case "image/png" -> b.length >= 8
                    && (b[0] & 0xFF) == 0x89 && b[1] == 0x50 && b[2] == 0x4E && b[3] == 0x47
                    && b[4] == 0x0D && b[5] == 0x0A && b[6] == 0x1A && b[7] == 0x0A;
            case "image/webp" -> b.length >= 12
                    && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                    && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P';
            default -> false;
        };
    }
}
