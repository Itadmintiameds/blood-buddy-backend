package bloodbuddy.backend.service;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;

/**
 * Storage port for recipient prescription images and PDFs. The browser uploads each file straight
 * to object storage via a short-lived presigned PUT URL so file bytes never pass through this server.
 */
public interface PrescriptionStoragePort {

    /**
     * Signs a PUT for this exact key, content type, and size. Objects are tagged {@code state=pending}
     * so an S3 lifecycle rule can expire abandoned uploads that were never attached to a request.
     */
    PresignedUpload presignUpload(String key, String contentType, long sizeBytes, Duration ttl);

    /** Returns stored object metadata for the key, or empty if nothing has been uploaded there. */
    Optional<StoredObject> find(String key);

    /** Updates the object's tag to {@code state=attached} so the lifecycle rule retains it. */
    void markAttached(String key);

    /** Signed GET URL for viewing the prescription. */
    String presignDownload(String key, Duration ttl);

    /** Headers the browser must include on the PUT request so the signature matches. */
    record PresignedUpload(String url, Map<String, String> requiredHeaders) {
    }

    record StoredObject(String contentType, long sizeBytes) {
    }
}
