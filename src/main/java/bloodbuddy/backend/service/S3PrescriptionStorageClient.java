package bloodbuddy.backend.service;

import lombok.RequiredArgsConstructor;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectTaggingRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.Tag;
import software.amazon.awssdk.services.s3.model.Tagging;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;

/**
 * S3 implementation of {@link PrescriptionStoragePort}. Stores recipient prescriptions under
 * {@code blood-requests/prescriptions/} with {@code state=pending}; the bucket's lifecycle rule expires
 * objects with that tag, and {@link #markAttached} retags a file once it belongs to a blood request.
 * Registered by {@link bloodbuddy.backend.config.AwsS3Config} when {@code aws.s3.bucket-name} is set.
 *
 * <p>Every header signed into the upload URL must be sent by the browser. AWS SDK 2.30+ adds checksum
 * headers to PutObject by default, which a browser can't compute, so the S3 client is built with
 * request checksum calculation WHEN_REQUIRED.
 */
@RequiredArgsConstructor
public class S3PrescriptionStorageClient implements PrescriptionStoragePort {

    private static final String PENDING_TAGGING = "state=pending";

    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final String bucketName;

    @Override
    public PresignedUpload presignUpload(String key, String contentType, long sizeBytes, Duration ttl) {
        PutObjectRequest put = PutObjectRequest.builder()
                .bucket(bucketName)
                .key(key)
                .contentType(contentType)
                .contentLength(sizeBytes)
                .tagging(PENDING_TAGGING)
                .build();
        String url = s3Presigner.presignPutObject(p -> p.signatureDuration(ttl).putObjectRequest(put))
                .url().toString();
        // Content-Length is signed too, but the browser sets it from the file itself.
        return new PresignedUpload(url, Map.of("Content-Type", contentType, "x-amz-tagging", PENDING_TAGGING));
    }

    @Override
    public Optional<StoredObject> find(String key) {
        try {
            HeadObjectResponse head = s3Client.headObject(HeadObjectRequest.builder()
                    .bucket(bucketName)
                    .key(key)
                    .build());
            return Optional.of(new StoredObject(head.contentType(), head.contentLength()));
        } catch (NoSuchKeyException e) {
            return Optional.empty();
        } catch (S3Exception e) {
            if (e.statusCode() == 404) {
                return Optional.empty();
            }
            throw e;
        }
    }

    @Override
    public void markAttached(String key) {
        s3Client.putObjectTagging(PutObjectTaggingRequest.builder()
                .bucket(bucketName)
                .key(key)
                .tagging(Tagging.builder()
                        .tagSet(Tag.builder().key("state").value("attached").build())
                        .build())
                .build());
    }

    @Override
    public String presignDownload(String key, Duration ttl) {
        GetObjectRequest get = GetObjectRequest.builder()
                .bucket(bucketName)
                .key(key)
                .build();
        return s3Presigner.presignGetObject(p -> p.signatureDuration(ttl).getObjectRequest(get))
                .url().toString();
    }
}
