package bloodbuddy.backend.dto.request;

import lombok.Builder;
import lombok.Getter;

/** Prescription attachment returned to the superadmin when viewing a blood request; {@code url} is a short-lived signed link. */
@Getter
@Builder
public class PrescriptionResponse {

    private final Long prescriptionId;
    private final String contentType;
    private final Long sizeBytes;
    private final String url;
}
