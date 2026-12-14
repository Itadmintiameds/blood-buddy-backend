package bloodbuddy.backend.service;

import bloodbuddy.backend.dto.master.BloodComponentResponse;
import bloodbuddy.backend.dto.master.BloodGroupResponse;
import bloodbuddy.backend.dto.master.HospitalResponse;
import bloodbuddy.backend.dto.master.RoleResponse;
import bloodbuddy.backend.mapper.BloodComponentMapper;
import bloodbuddy.backend.mapper.BloodGroupMapper;
import bloodbuddy.backend.mapper.HospitalMapper;
import bloodbuddy.backend.mapper.RoleMapper;
import bloodbuddy.backend.repository.BloodComponentsRepository;
import bloodbuddy.backend.repository.BloodGroupRepository;
import bloodbuddy.backend.repository.HospitalRepository;
import bloodbuddy.backend.repository.RolesRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class MasterService {

    private final BloodGroupRepository bloodGroupRepository;
    private final BloodComponentsRepository bloodComponentsRepository;
    private final RolesRepository rolesRepository;
    private final HospitalRepository hospitalRepository;

    public MasterService(BloodGroupRepository bloodGroupRepository,
                         BloodComponentsRepository bloodComponentsRepository,
                         RolesRepository rolesRepository,
                         HospitalRepository hospitalRepository) {
        this.bloodGroupRepository = bloodGroupRepository;
        this.bloodComponentsRepository = bloodComponentsRepository;
        this.rolesRepository = rolesRepository;
        this.hospitalRepository = hospitalRepository;
    }

    @Transactional(readOnly = true)
    public List<BloodGroupResponse> getBloodGroups() {
        return bloodGroupRepository.findAll().stream()
                .map(BloodGroupMapper::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<BloodComponentResponse> getBloodComponents() {
        return bloodComponentsRepository.findAll().stream()
                .map(BloodComponentMapper::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<RoleResponse> getRoles() {
        return rolesRepository.findAll().stream()
                .map(RoleMapper::toResponse)
                .toList();
    }

    /** Active hospitals for the recipient form's hospital dropdown. */
    @Transactional(readOnly = true)
    public List<HospitalResponse> getHospitals() {
        return hospitalRepository.findByIsActiveTrueOrderByHospitalNameAsc().stream()
                .map(HospitalMapper::toResponse)
                .toList();
    }
}
