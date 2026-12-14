package bloodbuddy.backend.service;

import bloodbuddy.backend.config.AwsS3Config;
import bloodbuddy.backend.config.S3Properties;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class S3PrescriptionStorageClientTest {

    private static final String KEY =
            "blood-requests/prescriptions/2026/12/10/550e8400-e29b-41d4-a716-446655440000.jpg";

    private final AwsS3Config config = new AwsS3Config();

    @Test
    void usesStubUnderDevProfileWhenBucketIsUnset() {
        S3Properties props = props("dummy");
        try (S3Client s3Client = config.s3Client(props);
             S3Presigner s3Presigner = config.s3Presigner(props)) {
            PrescriptionStoragePort storage = config.prescriptionStorage(
                    s3Client, s3Presigner, props, environment("dev"));

            assertThat(storage).isInstanceOf(StubPrescriptionStorageClient.class);
            var upload = storage.presignUpload(KEY, "image/jpeg", 1024L, Duration.ofMinutes(10));
            assertThat(upload.url()).startsWith("stub-prescription-storage://upload/");
            assertThat(storage.find(KEY)).contains(new PrescriptionStoragePort.StoredObject("image/jpeg", 1024L));
        }
    }

    @Test
    void failsAtStartupOutsideDevAndTestWhenBucketIsUnset() {
        S3Properties props = props("dummy");
        try (S3Client s3Client = config.s3Client(props);
             S3Presigner s3Presigner = config.s3Presigner(props)) {
            assertThatThrownBy(() -> config.prescriptionStorage(s3Client, s3Presigner, props, environment("prod")))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("aws.s3.bucket-name");
        }
    }

    @Test
    void presignsPutUrlWithoutDefaultChecksumHeadersWhenBucketConfigured() {
        S3Properties props = props("blood-buddy-test-bucket");
        try (S3Client s3Client = config.s3Client(props);
             S3Presigner s3Presigner = config.s3Presigner(props)) {
            PrescriptionStoragePort storage = config.prescriptionStorage(
                    s3Client, s3Presigner, props, environment("dev"));

            assertThat(storage).isInstanceOf(S3PrescriptionStorageClient.class);
            var upload = storage.presignUpload(KEY, "image/jpeg", 2048L, Duration.ofMinutes(10));

            assertThat(upload.url()).contains("blood-buddy-test-bucket");
            assertThat(upload.url()).contains("X-Amz-Signature=");
            assertThat(upload.url()).doesNotContain("x-amz-checksum-");
            assertThat(upload.url()).doesNotContain("x-amz-sdk-checksum-algorithm");
            assertThat(upload.requiredHeaders()).containsEntry("Content-Type", "image/jpeg")
                    .containsEntry("x-amz-tagging", "state=pending");

            String downloadUrl = storage.presignDownload(KEY, Duration.ofMinutes(15));
            assertThat(downloadUrl).contains("blood-buddy-test-bucket").contains("X-Amz-Signature=");
        }
    }

    private static S3Properties props(String bucketName) {
        S3Properties props = new S3Properties();
        props.setAccessKey("test-access-key");
        props.setSecretKey("test-secret-key");
        props.setRegion("ap-south-1");
        props.setBucketName(bucketName);
        return props;
    }

    private static MockEnvironment environment(String profile) {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles(profile);
        return environment;
    }
}
