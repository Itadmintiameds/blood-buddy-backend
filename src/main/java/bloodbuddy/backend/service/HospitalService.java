package bloodbuddy.backend.service;

import bloodbuddy.backend.common.PagedResponse;
import bloodbuddy.backend.dto.common.LocationOptionsResponse;
import bloodbuddy.backend.dto.master.HospitalFilterRequest;
import bloodbuddy.backend.dto.master.HospitalRequest;
import bloodbuddy.backend.dto.master.HospitalResponse;
import bloodbuddy.backend.entity.masters.Hospital;
import bloodbuddy.backend.exception.BadRequestException;
import bloodbuddy.backend.exception.ConflictException;
import bloodbuddy.backend.exception.ResourceNotFoundException;
import bloodbuddy.backend.mapper.HospitalMapper;
import bloodbuddy.backend.repository.BloodRequestRepository;
import bloodbuddy.backend.repository.HospitalRepository;
import bloodbuddy.backend.repository.specification.HospitalSpecifications;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * Superadmin management of the hospitals offered on the recipient blood request form, and the
 * lookup blood requests use to link a chosen hospital.
 */
@Service
public class HospitalService {

    private final HospitalRepository hospitalRepository;
    private final BloodRequestRepository bloodRequestRepository;

    public HospitalService(HospitalRepository hospitalRepository, BloodRequestRepository bloodRequestRepository) {
        this.hospitalRepository = hospitalRepository;
        this.bloodRequestRepository = bloodRequestRepository;
    }

    /** One page of hospitals matching the filters, by name unless the request sorts otherwise. */
    @Transactional(readOnly = true)
    public PagedResponse<HospitalResponse> list(HospitalFilterRequest filter, Pageable pageable) {
        Pageable sorted = pageable.getSort().isSorted()
                ? pageable
                : PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by("hospitalName"));
        return PagedResponse.fromPage(
                hospitalRepository.findAll(HospitalSpecifications.withFilters(filter), sorted)
                        .map(HospitalMapper::toResponse));
    }

    /** Distinct hospital cities and districts, for the listing's filter dropdowns. */
    @Transactional(readOnly = true)
    public LocationOptionsResponse getLocationOptions() {
        return LocationOptionsResponse.builder()
                .cities(hospitalRepository.findDistinctCities())
                .districts(hospitalRepository.findDistinctDistricts())
                .build();
    }

    @Transactional
    public HospitalResponse create(HospitalRequest request, String actor) {
        String name = request.getHospitalName().trim();
        if (hospitalRepository.existsByHospitalNameIgnoreCase(name)) {
            throw new ConflictException("A hospital named " + name + " already exists");
        }
        Hospital hospital = new Hospital();
        apply(hospital, request, name);
        hospital.setCreatedAt(LocalDateTime.now());
        hospital.setCreatedBy(actor);
        return HospitalMapper.toResponse(hospitalRepository.save(hospital));
    }

    @Transactional
    public HospitalResponse update(Long hospitalId, HospitalRequest request, String actor) {
        Hospital hospital = hospitalRepository.findById(hospitalId)
                .orElseThrow(() -> new ResourceNotFoundException("Hospital not found: " + hospitalId));
        String name = request.getHospitalName().trim();
        if (hospitalRepository.existsByHospitalNameIgnoreCaseAndHospitalIdNot(name, hospitalId)) {
            throw new ConflictException("A hospital named " + name + " already exists");
        }
        apply(hospital, request, name);
        hospital.setModifiedAt(LocalDateTime.now());
        hospital.setModifiedBy(actor);
        return HospitalMapper.toResponse(hospital);
    }

    /**
     * Deletes a hospital no blood request uses. One that is in use is refused so those requests keep
     * their hospital; deactivating it removes it from the forms instead.
     */
    @Transactional
    public void delete(Long hospitalId) {
        Hospital hospital = hospitalRepository.findById(hospitalId)
                .orElseThrow(() -> new ResourceNotFoundException("Hospital not found: " + hospitalId));
        if (bloodRequestRepository.existsByHospital_HospitalId(hospitalId)) {
            throw new ConflictException(hospital.getHospitalName()
                    + " is linked to blood requests and cannot be deleted; deactivate it instead");
        }
        hospitalRepository.delete(hospital);
    }

    /**
     * Resolves the hospital a blood request is linked to: null for an unlisted (typed-in) hospital,
     * the request's {@code current} hospital when it is kept, even if since deactivated, and
     * otherwise an existing active hospital.
     */
    @Transactional(readOnly = true)
    public Hospital findSelectable(Long hospitalId, Hospital current) {
        if (hospitalId == null) {
            return null;
        }
        if (current != null && hospitalId.equals(current.getHospitalId())) {
            return current;
        }
        Hospital hospital = hospitalRepository.findById(hospitalId)
                .orElseThrow(() -> new ResourceNotFoundException("Hospital not found: " + hospitalId));
        if (!Boolean.TRUE.equals(hospital.getIsActive())) {
            throw new BadRequestException("Hospital is no longer available: " + hospital.getHospitalName());
        }
        return hospital;
    }

    private static void apply(Hospital hospital, HospitalRequest request, String name) {
        hospital.setHospitalName(name);
        hospital.setAddress(blankToNull(request.getAddress()));
        hospital.setCity(request.getCity().trim());
        hospital.setDistrict(request.getDistrict().trim());
        hospital.setPincode(blankToNull(request.getPincode()));
        hospital.setAcceptsExternalBlood(request.getAcceptsExternalBlood());
        hospital.setIsActive(request.getIsActive());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
