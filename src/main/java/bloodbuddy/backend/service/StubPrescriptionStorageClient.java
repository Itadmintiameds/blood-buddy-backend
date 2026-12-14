package bloodbuddy.backend.service;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory stand-in used only under the {@code dev} or {@code test} profile when {@code aws.s3.bucket-name}
 * is unset (see {@link bloodbuddy.backend.config.AwsS3Config}). Issuing an upload records the metadata as if
 * the browser had uploaded it, so the flow can be exercised without a bucket.
 */
public class StubPrescriptionStorageClient implements PrescriptionStoragePort {

    private final Map<String, StoredObject> store = new ConcurrentHashMap<>();

    @Override
    public PresignedUpload presignUpload(String key, String contentType, long sizeBytes, Duration ttl) {
        store.put(key, new StoredObject(contentType, sizeBytes));
        return new PresignedUpload("stub-prescription-storage://upload/" + key,
                Map.of("Content-Type", contentType, "x-amz-tagging", "state=pending"));
    }

    @Override
    public Optional<StoredObject> find(String key) {
        return Optional.ofNullable(store.get(key));
    }

    @Override
    public void markAttached(String key) {
        // Nothing expires in memory.
    }

    @Override
    public String presignDownload(String key, Duration ttl) {
        return "stub-prescription-storage://download/" + key;
    }
}
