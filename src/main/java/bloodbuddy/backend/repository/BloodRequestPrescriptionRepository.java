package bloodbuddy.backend.repository;

import bloodbuddy.backend.entity.BloodRequestPrescription;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BloodRequestPrescriptionRepository extends JpaRepository<BloodRequestPrescription, Long> {

    boolean existsByS3Key(String s3Key);
}
