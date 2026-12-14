package bloodbuddy.backend.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Binds the {@code aws.s3.*} settings for S3 prescription storage.
 */
@Component
@ConfigurationProperties(prefix = "aws.s3")
@Getter
@Setter
public class S3Properties {

    private String accessKey;
    private String secretKey;
    private String region = "ap-south-1";
    private String bucketName;
}
