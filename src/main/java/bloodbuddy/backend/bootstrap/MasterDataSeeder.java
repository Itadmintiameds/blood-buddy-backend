package bloodbuddy.backend.bootstrap;

import bloodbuddy.backend.entity.masters.BloodComponents;
import bloodbuddy.backend.entity.masters.BloodGroup;
import bloodbuddy.backend.entity.masters.Hospital;
import bloodbuddy.backend.repository.BloodComponentsRepository;
import bloodbuddy.backend.repository.BloodGroupRepository;
import bloodbuddy.backend.repository.HospitalRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Seeds the blood-group and blood-component reference data if absent. Idempotent, so it
 * re-seeds after ddl-auto: create wipes the tables on restart. Without this, recipient
 * requests and add-availability calls 404 on missing groups/components.
 */
@Component
@Order(1)
public class MasterDataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(MasterDataSeeder.class);

    private static final List<String> BLOOD_GROUPS =
            List.of("A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-");

    // component name -> shelf life in days (informational; no expiry job runs yet)
    private static final List<BloodComponentSeed> BLOOD_COMPONENTS = List.of(
            new BloodComponentSeed("Packed Red Blood Cells (PRBC)", 42),
            new BloodComponentSeed("Random Donor Platelets (RDP)", 5),
            new BloodComponentSeed("Single Donor Platelets (SDP)", 5),
            new BloodComponentSeed("Fresh Frozen Plasma (FFP)", 365),
            new BloodComponentSeed("Whole Blood", 35),
            new BloodComponentSeed("Cryoprecipitate", 365));

    // Hospitals that only use blood from their own blood bank: requests for them are never sent
    // blood centre details. Superadmin manages further hospitals via /hospitals.
    private static final List<HospitalSeed> HOSPITALS = List.of(
            new HospitalSeed("JSS Hospital, Mysore",
                    "Mahathma Gandhi Road, Ramachandra Agrahara", "570004"),
            new HospitalSeed("Apollo BGS Hospitals, Mysuru",
                    "Adichunchanagiri Road, Kuvempu Nagara", "570023"),
            new HospitalSeed("Sri Jayadeva Institute of Cardiovascular Sciences and Research, Mysuru",
                    "8JVH+3W6, Kumbarakoppal, Vijay Nagar, Gokulam 3rd Stage, Mahadeshwara Badavane Layout",
                    "570016"));

    private final BloodGroupRepository bloodGroupRepository;
    private final BloodComponentsRepository bloodComponentsRepository;
    private final HospitalRepository hospitalRepository;

    public MasterDataSeeder(BloodGroupRepository bloodGroupRepository,
                            BloodComponentsRepository bloodComponentsRepository,
                            HospitalRepository hospitalRepository) {
        this.bloodGroupRepository = bloodGroupRepository;
        this.bloodComponentsRepository = bloodComponentsRepository;
        this.hospitalRepository = hospitalRepository;
    }

    @Override
    @Transactional
    public void run(String... args) {
        BLOOD_GROUPS.forEach(this::seedGroup);
        BLOOD_COMPONENTS.forEach(this::seedComponent);
        HOSPITALS.forEach(this::seedHospital);
    }

    private void seedGroup(String name) {
        if (bloodGroupRepository.existsByBloodGroupName(name)) {
            return;
        }
        BloodGroup group = new BloodGroup();
        group.setBloodGroupName(name);
        group.setIsActive(true);
        bloodGroupRepository.save(group);
        log.info("Seeded blood group {}", name);
    }

    private void seedComponent(BloodComponentSeed seed) {
        if (bloodComponentsRepository.existsByBloodComponentName(seed.name())) {
            return;
        }
        BloodComponents component = new BloodComponents();
        component.setBloodComponentName(seed.name());
        component.setShelfLifeDays(seed.shelfLifeDays());
        component.setIsActive(true);
        bloodComponentsRepository.save(component);
        log.info("Seeded blood component {}", seed.name());
    }

    // Only inserts missing hospitals, so a superadmin's later edits are never overwritten.
    private void seedHospital(HospitalSeed seed) {
        if (hospitalRepository.existsByHospitalNameIgnoreCase(seed.name())) {
            return;
        }
        Hospital hospital = new Hospital();
        hospital.setHospitalName(seed.name());
        hospital.setAddress(seed.address());
        hospital.setCity("Mysuru");
        hospital.setDistrict("Mysuru");
        hospital.setPincode(seed.pincode());
        hospital.setAcceptsExternalBlood(false);
        hospital.setIsActive(true);
        hospital.setCreatedAt(LocalDateTime.now());
        hospital.setCreatedBy("SYSTEM");
        hospitalRepository.save(hospital);
        log.info("Seeded hospital {}", seed.name());
    }

    private record HospitalSeed(String name, String address, String pincode) {
    }

    private record BloodComponentSeed(String name, Integer shelfLifeDays) {
    }
}
