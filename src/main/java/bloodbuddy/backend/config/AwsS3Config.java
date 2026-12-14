package bloodbuddy.backend.config;

import bloodbuddy.backend.service.PrescriptionStoragePort;
import bloodbuddy.backend.service.S3PrescriptionStorageClient;
import bloodbuddy.backend.service.StubPrescriptionStorageClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/**
 * Builds the AWS S3 client and presigner used for recipient prescription uploads/downloads, and picks the
 * prescription storage: S3 when {@code aws.s3.bucket-name} is set, an in-memory stub under the {@code dev}
 * or {@code test} profile when it isn't, and a startup failure under any other profile.
 *
 * <p>Uses explicit keys when configured; otherwise falls back to the SDK default chain
 * (env vars, ECS task role, instance profile, ~/.aws), matching {@link AwsWhatsAppConfig}.
 */
@Configuration
public class AwsS3Config {

    private static final Logger log = LoggerFactory.getLogger(AwsS3Config.class);
    private static final String PLACEHOLDER = "dummy";

    @Bean
    public S3Client s3Client(S3Properties props) {
        return S3Client.builder()
                .region(Region.of(props.getRegion()))
                .credentialsProvider(credentialsProvider(props.getAccessKey(), props.getSecretKey()))
                // Otherwise SDK 2.30+ signs checksum headers into upload URLs that a browser can't send.
                .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                .build();
    }

    // Signs the URLs the browser uses to upload and superadmin uses to view prescriptions.
    @Bean
    public S3Presigner s3Presigner(S3Properties props) {
        return S3Presigner.builder()
                .region(Region.of(props.getRegion()))
                .credentialsProvider(credentialsProvider(props.getAccessKey(), props.getSecretKey()))
                .build();
    }

    @Bean
    public PrescriptionStoragePort prescriptionStorage(S3Client s3Client, S3Presigner s3Presigner,
                                                       S3Properties props, Environment environment) {
        if (isSet(props.getBucketName())) {
            return new S3PrescriptionStorageClient(s3Client, s3Presigner, props.getBucketName());
        }
        if (environment.acceptsProfiles(Profiles.of("dev", "test"))) {
            log.warn("aws.s3.bucket-name is not set; prescription uploads are stubbed in memory");
            return new StubPrescriptionStorageClient();
        }
        throw new IllegalStateException("aws.s3.bucket-name (AWS_BUCKET_NAME) must be set to store prescriptions");
    }

    private static AwsCredentialsProvider credentialsProvider(String accessKey, String secretKey) {
        if (isSet(accessKey) && isSet(secretKey)) {
            return StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKey, secretKey));
        }
        return DefaultCredentialsProvider.create();
    }

    private static boolean isSet(String value) {
        return value != null && !value.isBlank() && !PLACEHOLDER.equalsIgnoreCase(value);
    }
}
