package bloodbuddy.backend.service;

import bloodbuddy.backend.dto.request.BloodRequestDetailResponse;
import bloodbuddy.backend.dto.request.BloodRequestResponse;
import bloodbuddy.backend.dto.request.BloodRequestSubmission;
import bloodbuddy.backend.dto.request.PrescriptionResponse;
import bloodbuddy.backend.entity.BloodRequest;
import bloodbuddy.backend.entity.BloodRequestPrescription;
import bloodbuddy.backend.entity.BloodRequestStatus;
import bloodbuddy.backend.entity.ConsentForm;
import bloodbuddy.backend.entity.masters.BloodComponents;
import bloodbuddy.backend.entity.masters.BloodGroup;
import bloodbuddy.backend.enums.ConsentType;
import bloodbuddy.backend.exception.ConflictException;
import bloodbuddy.backend.repository.BloodComponentsRepository;
import bloodbuddy.backend.repository.BloodDonorDetailsRepository;
import bloodbuddy.backend.repository.BloodGroupRepository;
import bloodbuddy.backend.repository.BloodRequestCentreRepository;
import bloodbuddy.backend.repository.BloodRequestDonationRepository;
import bloodbuddy.backend.repository.BloodRequestRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BloodRequestPrescriptionFlowTest {

    private static final String KEY =
            "blood-requests/prescriptions/2026/12/10/550e8400-e29b-41d4-a716-446655440000.png";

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
    private BloodRequestCentreRepository bloodRequestCentreRepository;
    @Mock
    private BloodRequestDonationRepository bloodRequestDonationRepository;
    @Mock
    private BloodDonorDetailsRepository bloodDonorDetailsRepository;
    @Mock
    private HospitalService hospitalService;

    @Test
    void submitAttachesPrescriptionsToRequestAndKeepsThemBeforeNotifying() {
        BloodRequestPrescription staged = stageSubmission();
        when(bloodRequestRepository.saveAndFlush(any())).thenAnswer(inv -> {
            BloodRequest saved = inv.getArgument(0);
            saved.setBloodRequestId(101L);
            return saved;
        });
        when(matchingService.matchAndNotify(any())).thenReturn(1);

        BloodRequestResponse response = requestService().submit(submission());

        assertThat(response.getBloodRequestId()).isEqualTo(101L);
        assertThat(response.getStatus()).isEqualTo(BloodRequestStatus.CENTRES_FOUND);

        ArgumentCaptor<BloodRequest> savedCaptor = ArgumentCaptor.forClass(BloodRequest.class);
        verify(bloodRequestRepository).saveAndFlush(savedCaptor.capture());
        BloodRequest saved = savedCaptor.getValue();
        assertThat(saved.getPrescriptions()).singleElement().satisfies(p -> {
            assertThat(p.getBloodRequest()).isSameAs(saved);
            assertThat(p.getS3Key()).isEqualTo(KEY);
            assertThat(p.getCreatedBy()).isEqualTo("PUBLIC");
        });

        InOrder order = inOrder(bloodRequestRepository, prescriptionService, matchingService);
        order.verify(bloodRequestRepository).saveAndFlush(any());
        order.verify(prescriptionService).keep(List.of(staged));
        order.verify(matchingService).matchAndNotify(any());
    }

    @Test
    void submitReportsConflictWhenSameFileWasAttachedConcurrently() {
        stageSubmission();
        when(bloodRequestRepository.saveAndFlush(any()))
                .thenThrow(new DataIntegrityViolationException("uq_brp_s3_key"));

        assertThatThrownBy(() -> requestService().submit(submission()))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already attached");

        verify(prescriptionService, never()).keep(any());
        verify(matchingService, never()).matchAndNotify(any());
    }

    @Test
    void superadminDetailIncludesPrescriptions() {
        AdminBloodRequestService adminService = new AdminBloodRequestService(
                bloodRequestRepository, bloodRequestCentreRepository, bloodRequestDonationRepository,
                bloodDonorDetailsRepository, bloodGroupRepository, bloodComponentsRepository,
                matchingService, prescriptionService, hospitalService);

        BloodRequest request = new BloodRequest();
        request.setBloodRequestId(101L);
        request.setRecipientName("Asha");
        request.setBloodGroup(new BloodGroup(1L, "O+", true));
        request.setBloodComponent(new BloodComponents(1L, "Whole Blood", 35, true));
        request.setStatus(BloodRequestStatus.CENTRES_FOUND);

        PrescriptionResponse prescription = PrescriptionResponse.builder()
                .prescriptionId(5L)
                .contentType("image/png")
                .sizeBytes(1024L)
                .url("https://s3/presigned-get")
                .build();

        when(bloodRequestRepository.findById(101L)).thenReturn(Optional.of(request));
        when(bloodRequestCentreRepository.findByBloodRequest_BloodRequestId(101L)).thenReturn(List.of());
        when(bloodRequestDonationRepository.findByBloodRequest_BloodRequestId(101L)).thenReturn(List.of());
        when(prescriptionService.view(request)).thenReturn(List.of(prescription));

        BloodRequestDetailResponse detail = adminService.getDetail(101L);

        assertThat(detail.getPrescriptions()).singleElement().satisfies(p -> {
            assertThat(p.getPrescriptionId()).isEqualTo(5L);
            assertThat(p.getUrl()).isEqualTo("https://s3/presigned-get");
        });
    }

    private BloodRequestService requestService() {
        return new BloodRequestService(bloodRequestRepository, bloodGroupRepository,
                bloodComponentsRepository, matchingService, consentService, prescriptionService,
                hospitalService);
    }

    private BloodRequestPrescription stageSubmission() {
        ConsentForm consent = new ConsentForm(1L, ConsentType.RECIPIENT, "v1", "t", "c", true, null);
        BloodRequestPrescription staged = new BloodRequestPrescription();
        staged.setS3Key(KEY);
        staged.setContentType("image/png");
        staged.setSizeBytes(1024L);

        when(consentService.requireAccepted(ConsentType.RECIPIENT, "v1")).thenReturn(consent);
        when(bloodGroupRepository.findById(1L)).thenReturn(Optional.of(new BloodGroup(1L, "O+", true)));
        when(bloodComponentsRepository.findById(1L))
                .thenReturn(Optional.of(new BloodComponents(1L, "Whole Blood", 35, true)));
        when(prescriptionService.checkUploaded(List.of(KEY))).thenReturn(List.of(staged));
        return staged;
    }

    private static BloodRequestSubmission submission() {
        BloodRequestSubmission submission = new BloodRequestSubmission();
        submission.setRecipientName("Asha");
        submission.setMobileNumber("9876543210");
        submission.setBloodGroupId(1L);
        submission.setBloodComponentId(1L);
        submission.setRequiredUnits(2L);
        submission.setCity("Bengaluru");
        submission.setDistrict("Bengaluru Urban");
        submission.setConsentAccepted(true);
        submission.setConsentVersion("v1");
        submission.setPrescriptionKeys(List.of(KEY));
        return submission;
    }
}
