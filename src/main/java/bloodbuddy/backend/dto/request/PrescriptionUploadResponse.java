package bloodbuddy.backend.dto.request;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.Map;

/**
 * Where to PUT one prescription file. The browser sends the file to {@code uploadUrl} with {@code headers},
 * then passes {@code key} in {@link BloodRequestSubmission#getPrescriptionKeys()}.
 */
@Getter
@Builder
public class PrescriptionUploadResponse {

    private final String key;
    private final String uploadUrl;
    private final Map<String, String> headers;
    private final Instant expiresAt;
}
