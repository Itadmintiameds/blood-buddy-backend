package bloodbuddy.backend.dto.master;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class HospitalResponse {

    private final Long hospitalId;
    private final String hospitalName;
    private final String address;
    private final String city;
    private final String district;
    private final String pincode;
    private final Boolean acceptsExternalBlood;
    private final Boolean isActive;
}
