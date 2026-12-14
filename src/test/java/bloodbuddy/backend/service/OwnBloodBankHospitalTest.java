package bloodbuddy.backend.service;

import bloodbuddy.backend.dto.request.BloodRequestResponse;
import bloodbuddy.backend.dto.request.BloodRequestSubmission;
import bloodbuddy.backend.dto.request.BloodRequestUpdateRequest;
import bloodbuddy.backend.entity.BloodRequest;
import bloodbuddy.backend.entity.BloodRequestStatus;
import bloodbuddy.backend.entity.ConsentForm;
import bloodbuddy.backend.entity.masters.BloodComponents;
import bloodbuddy.backend.entity.masters.BloodGroup;
import bloodbuddy.backend.entity.masters.Hospital;
import bloodbuddy.backend.enums.ConsentType;
import bloodbuddy.backend.exception.BadRequestException;
import bloodbuddy.backend.repository.BloodComponentsRepository;
import bloodbuddy.backend.repository.BloodDonorDetailsRepository;
import bloodbuddy.backend.repository.BloodGroupRepository;
import bloodbuddy.backend.repository.BloodRequestCentreRepository;
import bloodbuddy.backend.repository.BloodRequestDonationRepository;
import bloodbuddy.backend.repository.BloodRequestRepository;
import bloodbuddy.backend.repository.HospitalRepository;
import bloodbuddy.backend.repository.InventoryRepository;
import bloodbuddy.backend.repository.NotificationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OwnBloodBankHospitalTest {

    @Mock
    private BloodRequestRepository bloodRequestRepository;
    @Mock
    private BloodGroupRepository bloodGroupRepository;
    @Mock
    private BloodComponentsRepository bloodComponentsRepository;
    @Mock
    private MatchingService matchingService;
    @Mock
    private ConsentService consentService;
    @Mock
    private PrescriptionService prescriptionService;
    @Mock
    private HospitalRepository hospitalRepository;
    @Mock
    private InventoryRepository inventoryRepository;
    @Mock
    private BloodRequestCentreRepository bloodRequestCentreRepository;
    @Mock
    private NotificationRepository notificationRepository;
    @Mock
    private NotificationService notificationService;
    @Mock
    private BloodRequestDonationRepository bloodRequestDonationRepository;
    @Mock
    private BloodDonorDetailsRepository bloodDonorDetailsRepository;

    @Test
    void editSwitchingToOwnBloodBankHospitalClearsMatchedCentresAndRematches() {
        BloodRequest request = openRequest();
        request.setHospitalName("Some clinic");
        when(bloodRequestRepository.findById(101L)).thenReturn(Optional.of(request));
        when(hospitalRepository.findById(7L)).thenReturn(Optional.of(hospital(false, true)));
        when(matchingService.matchAndNotify(request)).thenReturn(0);

        BloodRequestUpdateRequest update = update();
        update.setHospitalId(7L);
        update.setHospitalName("typed text is ignored");
        adminService().update(101L, update, "admin");

        verify(bloodRequestCentreRepository).deleteByBloodRequest_BloodRequestId(101L);
        verify(matchingService).matchAndNotify(request);
        assertThat(request.getHospital().getHospitalId()).isEqualTo(7L);
        assertThat(request.getHospitalName()).isEqualTo("JSS Hospital, Mysore");
        assertThat(request.getStatus()).isEqualTo(BloodRequestStatus.NO_CENTRES_FOUND);
    }

    @Test
    void editKeepingDeactivatedHospitalDoesNotFailOrRematch() {
        BloodRequest request = openRequest();
        Hospital deactivated = hospital(false, false);
        request.setHospital(deactivated);
        request.setHospitalName(deactivated.getHospitalName());
        when(bloodRequestRepository.findById(101L)).thenReturn(Optional.of(request));

        BloodRequestUpdateRequest update = update();
        update.setHospitalId(7L);
        adminService().update(101L, update, "admin");

        assertThat(request.getHospital()).isSameAs(deactivated);
        verify(matchingService, never()).matchAndNotify(any());
        verify(hospitalRepository, never()).findById(any());
    }

    @Test
    void editChoosingOtherHospitalUnlinksListedHospital() {
        BloodRequest request = openRequest();
        request.setHospital(hospital(false, true));
        when(bloodRequestRepository.findById(101L)).thenReturn(Optional.of(request));
        when(matchingService.matchAndNotify(request)).thenReturn(2);

        BloodRequestUpdateRequest update = update();
        update.setHospitalName("City Clinic");
        adminService().update(101L, update, "admin");

        assertThat(request.getHospital()).isNull();
        assertThat(request.getHospitalName()).isEqualTo("City Clinic");
        assertThat(request.getStatus()).isEqualTo(BloodRequestStatus.CENTRES_FOUND);
    }

    @Test
    void matchingSkipsHospitalThatUsesItsOwnBloodBank() {
        MatchingService matching = new MatchingService(inventoryRepository, bloodRequestCentreRepository,
                notificationRepository, notificationService);
        BloodRequest request = new BloodRequest();
        request.setHospital(hospital(false, true));

        assertThat(matching.matchAndNotify(request)).isZero();

        verifyNoInteractions(inventoryRepository, bloodRequestCentreRepository,
                notificationRepository, notificationService);
    }

    @Test
    void submitForOwnBloodBankHospitalUsesListedNameAndReportsDonorOutreach() {
        stageSubmission();
        when(hospitalRepository.findById(7L)).thenReturn(Optional.of(hospital(false, true)));
        when(bloodRequestRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
        when(matchingService.matchAndNotify(any())).thenReturn(0);

        BloodRequestSubmission submission = submission();
        submission.setHospitalId(7L);
        submission.setHospitalName("jss");
        BloodRequestResponse response = requestService().submit(submission);

        assertThat(response.isMatched()).isFalse();
        assertThat(response.isHospitalUsesOwnBloodBank()).isTrue();
        assertThat(response.getStatus()).isEqualTo(BloodRequestStatus.NO_CENTRES_FOUND);
        assertThat(response.getMessage()).contains("uses its own blood bank");

        ArgumentCaptor<BloodRequest> saved = ArgumentCaptor.forClass(BloodRequest.class);
        verify(bloodRequestRepository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getHospital().getHospitalId()).isEqualTo(7L);
        assertThat(saved.getValue().getHospitalName()).isEqualTo("JSS Hospital, Mysore");
    }

    @Test
    void submitRejectsInactiveHospitalBeforeSaving() {
        ConsentForm consent = new ConsentForm(1L, ConsentType.RECIPIENT, "v1", "t", "c", true, null);
        when(consentService.requireAccepted(ConsentType.RECIPIENT, "v1")).thenReturn(consent);
        when(bloodGroupRepository.findById(1L)).thenReturn(Optional.of(new BloodGroup(1L, "O+", true)));
        when(bloodComponentsRepository.findById(1L))
                .thenReturn(Optional.of(new BloodComponents(1L, "Whole Blood", 35, true)));
        when(hospitalRepository.findById(7L)).thenReturn(Optional.of(hospital(false, false)));

        BloodRequestSubmission submission = submission();
        submission.setHospitalId(7L);

        assertThatThrownBy(() -> requestService().submit(submission))
                .isInstanceOf(BadRequestException.class);
        verify(bloodRequestRepository, never()).saveAndFlush(any());
    }

    private AdminBloodRequestService adminService() {
        when(bloodGroupRepository.findById(1L)).thenReturn(Optional.of(new BloodGroup(1L, "O+", true)));
        when(bloodComponentsRepository.findById(1L))
                .thenReturn(Optional.of(new BloodComponents(1L, "Whole Blood", 35, true)));
        return new AdminBloodRequestService(bloodRequestRepository, bloodRequestCentreRepository,
                bloodRequestDonationRepository, bloodDonorDetailsRepository, bloodGroupRepository,
                bloodComponentsRepository, matchingService, prescriptionService,
                new HospitalService(hospitalRepository, bloodRequestRepository));
    }

    // Open request whose matching inputs equal update(), so only the hospital differs.
    private static BloodRequest openRequest() {
        BloodRequest request = new BloodRequest();
        request.setBloodRequestId(101L);
        request.setBloodGroup(new BloodGroup(1L, "O+", true));
        request.setBloodComponent(new BloodComponents(1L, "Whole Blood", 35, true));
        request.setCity("Mysuru");
        request.setDistrict("Mysuru");
        request.setStatus(BloodRequestStatus.CENTRES_FOUND);
        return request;
    }

    private static BloodRequestUpdateRequest update() {
        BloodRequestUpdateRequest update = new BloodRequestUpdateRequest();
        update.setRecipientName("Asha");
        update.setMobileNumber("9876543210");
        update.setBloodGroupId(1L);
        update.setBloodComponentId(1L);
        update.setRequiredUnits(2L);
        update.setCity("Mysuru");
        update.setDistrict("Mysuru");
        return update;
    }

    private BloodRequestService requestService() {
        return new BloodRequestService(bloodRequestRepository, bloodGroupRepository,
                bloodComponentsRepository, matchingService, consentService, prescriptionService,
                new HospitalService(hospitalRepository, bloodRequestRepository));
    }

    private void stageSubmission() {
        ConsentForm consent = new ConsentForm(1L, ConsentType.RECIPIENT, "v1", "t", "c", true, null);
        when(consentService.requireAccepted(ConsentType.RECIPIENT, "v1")).thenReturn(consent);
        when(bloodGroupRepository.findById(1L)).thenReturn(Optional.of(new BloodGroup(1L, "O+", true)));
        when(bloodComponentsRepository.findById(1L))
                .thenReturn(Optional.of(new BloodComponents(1L, "Whole Blood", 35, true)));
        when(prescriptionService.checkUploaded(any())).thenReturn(List.of());
    }

    private static Hospital hospital(boolean acceptsExternalBlood, boolean active) {
        Hospital hospital = new Hospital();
        hospital.setHospitalId(7L);
        hospital.setHospitalName("JSS Hospital, Mysore");
        hospital.setCity("Mysuru");
        hospital.setDistrict("Mysuru");
        hospital.setAcceptsExternalBlood(acceptsExternalBlood);
        hospital.setIsActive(active);
        return hospital;
    }

    private static BloodRequestSubmission submission() {
        BloodRequestSubmission submission = new BloodRequestSubmission();
        submission.setRecipientName("Asha");
        submission.setMobileNumber("9876543210");
        submission.setBloodGroupId(1L);
        submission.setBloodComponentId(1L);
        submission.setRequiredUnits(2L);
        submission.setCity("Mysuru");
        submission.setDistrict("Mysuru");
        submission.setConsentAccepted(true);
        submission.setConsentVersion("v1");
        submission.setPrescriptionKeys(List.of("k"));
        return submission;
    }
}
