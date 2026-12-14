package bloodbuddy.backend.dto.request;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class BloodRequestSubmission {

    @NotBlank(message = "recipientName is required")
    @Size(max = 255, message = "recipientName must be at most 255 characters")
    private String recipientName;

    @NotBlank(message = "mobileNumber is required")
    @Size(max = 255, message = "mobileNumber must be at most 255 characters")
    private String mobileNumber;

    @NotNull(message = "bloodComponentId is required")
    private Long bloodComponentId;

    @NotNull(message = "bloodGroupId is required")
    private Long bloodGroupId;

    @NotNull(message = "requiredUnits is required")
    @Positive(message = "requiredUnits must be greater than zero")
    private Long requiredUnits;

    // private LocalDate dob;
    private Integer age;

    // A hospital from /public/masters/hospitals; omit it and send hospitalName for an unlisted hospital.
    @Positive(message = "hospitalId must be greater than zero")
    private Long hospitalId;

    @Size(max = 255, message = "hospitalName must be at most 255 characters")
    private String hospitalName;

    @Size(max = 255, message = "address must be at most 255 characters")
    private String address;

    @NotBlank(message = "city is required")
    @Size(max = 255, message = "city must be at most 255 characters")
    private String city;

    @NotBlank(message = "district is required")
    @Size(max = 255, message = "district must be at most 255 characters")
    private String district;

    // Optional: matching falls back to city/district when it is absent.
    @Size(max = 255, message = "pincode must be at most 255 characters")
    private String pincode;

    // Consent checkbox on the form; the submission is rejected unless it is ticked.
    @AssertTrue(message = "Consent must be accepted")
    private boolean consentAccepted;

    // Version of the consent text shown on the form (e.g. "v1"), so we know exactly what was agreed to.
    @NotBlank(message = "Consent version is required")
    @Size(max = 20)
    private String consentVersion;

    // Keys of prescription images/PDFs already uploaded via /public/blood-requests/prescriptions/upload-urls.
    @NotEmpty(message = "At least one prescription file is required")
    @Size(max = 5, message = "At most 5 prescription files can be attached")
    private List<@NotBlank(message = "Prescription key must not be blank") String> prescriptionKeys;
}
