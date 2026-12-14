package bloodbuddy.backend.service;

import bloodbuddy.backend.dto.master.HospitalRequest;
import bloodbuddy.backend.dto.master.HospitalResponse;
import bloodbuddy.backend.entity.masters.Hospital;
import bloodbuddy.backend.exception.BadRequestException;
import bloodbuddy.backend.exception.ConflictException;
import bloodbuddy.backend.exception.ResourceNotFoundException;
import bloodbuddy.backend.mapper.HospitalMapper;
import bloodbuddy.backend.repository.HospitalRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Superadmin management of the hospitals offered on the recipient blood request form, and the
 * lookup blood requests use to link a chosen hospital.
 */
@Service
public class HospitalService {

    private final HospitalRepository hospitalRepository;

    public HospitalService(HospitalRepository hospitalRepository) {
        this.hospitalRepository = hospitalRepository;
    }

    @Transactional(readOnly = true)
    public List<HospitalResponse> listAll() {
        return hospitalRepository.findAllByOrderByHospitalNameAsc().stream()
                .map(HospitalMapper::toResponse)
                .toList();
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
