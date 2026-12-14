package bloodbuddy.backend.repository;

import bloodbuddy.backend.entity.masters.Hospital;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface HospitalRepository extends JpaRepository<Hospital, Long>, JpaSpecificationExecutor<Hospital> {

    boolean existsByHospitalNameIgnoreCase(String hospitalName);

    boolean existsByHospitalNameIgnoreCaseAndHospitalIdNot(String hospitalName, Long hospitalId);

    List<Hospital> findByIsActiveTrueOrderByHospitalNameAsc();

    @Query("SELECT DISTINCT h.city FROM Hospital h WHERE h.city IS NOT NULL AND h.city <> '' ORDER BY h.city")
    List<String> findDistinctCities();

    @Query("SELECT DISTINCT h.district FROM Hospital h WHERE h.district IS NOT NULL AND h.district <> '' ORDER BY h.district")
    List<String> findDistinctDistricts();
}
