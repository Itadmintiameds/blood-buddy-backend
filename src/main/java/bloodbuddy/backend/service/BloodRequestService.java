package bloodbuddy.backend.service;

import bloodbuddy.backend.dto.request.BloodRequestResponse;
import bloodbuddy.backend.dto.request.BloodRequestSubmission;
import bloodbuddy.backend.entity.BloodRequest;
import bloodbuddy.backend.entity.BloodRequestPrescription;
import bloodbuddy.backend.entity.BloodRequestStatus;
import bloodbuddy.backend.entity.ConsentForm;
import bloodbuddy.backend.entity.masters.BloodComponents;
import bloodbuddy.backend.entity.masters.BloodGroup;
import bloodbuddy.backend.entity.masters.Hospital;
import bloodbuddy.backend.enums.ConsentType;
import bloodbuddy.backend.exception.ConflictException;
import bloodbuddy.backend.exception.ResourceNotFoundException;
import bloodbuddy.backend.repository.BloodComponentsRepository;
import bloodbuddy.backend.repository.BloodGroupRepository;
import bloodbuddy.backend.repository.BloodRequestRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class BloodRequestService {

    private final BloodRequestRepository bloodRequestRepository;
    private final BloodGroupRepository bloodGroupRepository;
    private final BloodComponentsRepository bloodComponentsRepository;
    private final MatchingService matchingService;
    private final ConsentService consentService;
    private final PrescriptionService prescriptionService;
    private final HospitalService hospitalService;

    public BloodRequestService(BloodRequestRepository bloodRequestRepository,
                               BloodGroupRepository bloodGroupRepository,
                               BloodComponentsRepository bloodComponentsRepository,
                               MatchingService matchingService,
                               ConsentService consentService,
                               PrescriptionService prescriptionService,
                               HospitalService hospitalService) {
        this.bloodRequestRepository = bloodRequestRepository;
        this.bloodGroupRepository = bloodGroupRepository;
        this.bloodComponentsRepository = bloodComponentsRepository;
        this.matchingService = matchingService;
        this.consentService = consentService;
        this.prescriptionService = prescriptionService;
        this.hospitalService = hospitalService;
    }

    @Transactional
    public BloodRequestResponse submit(BloodRequestSubmission submission) {
        ConsentForm consentForm = consentService.requireAccepted(ConsentType.RECIPIENT, submission.getConsentVersion());
        BloodGroup bloodGroup = bloodGroupRepository.findById(submission.getBloodGroupId())
                .orElseThrow(() -> new ResourceNotFoundException("Blood group not found: " + submission.getBloodGroupId()));
        BloodComponents bloodComponent = bloodComponentsRepository.findById(submission.getBloodComponentId())
                .orElseThrow(() -> new ResourceNotFoundException("Blood component not found: " + submission.getBloodComponentId()));

        Hospital hospital = hospitalService.findSelectable(submission.getHospitalId(), null);

        // Checked against S3 before anything is saved.
        List<BloodRequestPrescription> prescriptions = prescriptionService.checkUploaded(submission.getPrescriptionKeys());

        LocalDateTime now = LocalDateTime.now();
        BloodRequest request = new BloodRequest();
        request.setRecipientName(submission.getRecipientName());
        request.setMobileNumber(submission.getMobileNumber());
        request.setBloodComponent(bloodComponent);
        request.setBloodGroup(bloodGroup);
        request.setRequiredUnits(submission.getRequiredUnits());
        // request.setDob(submission.getDob());
        request.setAge(submission.getAge());
        request.setHospital(hospital);
        // A listed hospital's own name wins over whatever text was sent with it.
        request.setHospitalName(hospital != null ? hospital.getHospitalName() : submission.getHospitalName());
        request.setAddress(submission.getAddress());
        request.setCity(submission.getCity());
        request.setDistrict(submission.getDistrict());
        request.setPincode(submission.getPincode());
        request.setConsentAcceptedAt(now);
        request.setConsentForm(consentForm);
        request.setCreatedAt(now);
        request.setCreatedBy("PUBLIC");
        for (BloodRequestPrescription prescription : prescriptions) {
            prescription.setCreatedAt(now);
            prescription.setCreatedBy("PUBLIC");
            request.addPrescription(prescription);
        }

        try {
            // Cascades to the prescriptions.
            request = bloodRequestRepository.saveAndFlush(request);
        } catch (DataIntegrityViolationException e) {
            // Another request attached the same file between checkUploaded and this insert.
            throw new ConflictException("A prescription file is already attached to another request; upload it again");
        }

        // Before notifying anyone, so a failed retag rolls back a request no one has heard about yet.
        prescriptionService.keep(prescriptions);

        int matchedCentres = matchingService.matchAndNotify(request);

        request.setStatus(matchedCentres > 0
                ? BloodRequestStatus.CENTRES_FOUND
                : BloodRequestStatus.NO_CENTRES_FOUND);

        boolean ownBloodBankOnly = hospital != null && hospital.usesOwnBloodBankOnly();
        String message;
        if (matchedCentres > 0) {
            message = "Request matched with " + matchedCentres + " blood centre(s); they are being notified";
        } else if (ownBloodBankOnly) {
            message = hospital.getHospitalName() + " uses its own blood bank; our team will arrange donors";
        } else {
            message = "No centre matched; our team will arrange donor outreach";
        }

        return BloodRequestResponse.builder()
                .bloodRequestId(request.getBloodRequestId())
                .matched(matchedCentres > 0)
                .matchedCentreCount(matchedCentres)
                .hospitalUsesOwnBloodBank(ownBloodBankOnly)
                .status(request.getStatus())
                .message(message)
                .build();
    }
}
