package bloodbuddy.backend.mapper;

import bloodbuddy.backend.dto.master.HospitalResponse;
import bloodbuddy.backend.entity.masters.Hospital;

/** Maps {@link Hospital} entities to their response DTOs. */
public final class HospitalMapper {

    private HospitalMapper() {
    }

    public static HospitalResponse toResponse(Hospital hospital) {
        return HospitalResponse.builder()
                .hospitalId(hospital.getHospitalId())
                .hospitalName(hospital.getHospitalName())
                .address(hospital.getAddress())
                .city(hospital.getCity())
                .district(hospital.getDistrict())
                .pincode(hospital.getPincode())
                .acceptsExternalBlood(hospital.getAcceptsExternalBlood())
                .isActive(hospital.getIsActive())
                .build();
    }
}
