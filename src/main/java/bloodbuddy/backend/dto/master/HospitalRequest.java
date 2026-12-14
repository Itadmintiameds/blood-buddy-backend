package bloodbuddy.backend.dto.master;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** Superadmin create/edit of a hospital shown on the recipient blood request form. */
@Getter
@Setter
public class HospitalRequest {

    @NotBlank(message = "hospitalName is required")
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

    @Pattern(regexp = "^$|^\\d{6}$", message = "pincode must be 6 digits")
    private String pincode;

    // False for hospitals that only use their own blood bank: no centre details are sent.
    @NotNull(message = "acceptsExternalBlood is required")
    private Boolean acceptsExternalBlood;

    @NotNull(message = "isActive is required")
    private Boolean isActive;
}
