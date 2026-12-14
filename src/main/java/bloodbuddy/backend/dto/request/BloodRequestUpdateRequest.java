package bloodbuddy.backend.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * Superadmin edit of a blood request. Full replacement of the editable fields. Changing a
 * matching input (blood group, component or location) on an open request re-runs centre
 * matching; status/closure is otherwise managed through the close endpoint.
 */
@Getter
@Setter
public class BloodRequestUpdateRequest {

    @NotBlank(message = "recipientName is required")
    @Size(max = 255, message = "recipientName must be at most 255 characters")
    private String recipientName;

    @NotBlank(message = "mobileNumber is required")
    @Size(max = 255, message = "mobileNumber must be at most 255 characters")
    private String mobileNumber;

    @NotNull(message = "bloodGroupId is required")
    private Long bloodGroupId;

    @NotNull(message = "bloodComponentId is required")
    private Long bloodComponentId;

    @NotNull(message = "requiredUnits is required")
    @Positive(message = "requiredUnits must be greater than zero")
    private Long requiredUnits;

    @Positive(message = "age must be greater than zero")
    private Integer age;

    // A listed hospital; omit it (and send hospitalName) for an unlisted one, which unlinks any listed hospital.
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

    @Size(max = 255, message = "pincode must be at most 255 characters")
    private String pincode;
}
