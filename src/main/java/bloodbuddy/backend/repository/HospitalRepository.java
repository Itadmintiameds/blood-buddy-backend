package bloodbuddy.backend.repository;

import bloodbuddy.backend.entity.masters.Hospital;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface HospitalRepository extends JpaRepository<Hospital, Long> {

    boolean existsByHospitalNameIgnoreCase(String hospitalName);

    boolean existsByHospitalNameIgnoreCaseAndHospitalIdNot(String hospitalName, Long hospitalId);

    List<Hospital> findByIsActiveTrueOrderByHospitalNameAsc();

    List<Hospital> findAllByOrderByHospitalNameAsc();
}
