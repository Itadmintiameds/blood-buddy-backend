package bloodbuddy.backend.service;

import bloodbuddy.backend.dto.request.PrescriptionResponse;
import bloodbuddy.backend.dto.request.PrescriptionUploadRequest;
import bloodbuddy.backend.dto.request.PrescriptionUploadResponse;
import bloodbuddy.backend.entity.BloodRequest;
import bloodbuddy.backend.entity.BloodRequestPrescription;
import bloodbuddy.backend.exception.BadRequestException;
import bloodbuddy.backend.repository.BloodRequestPrescriptionRepository;
import bloodbuddy.backend.service.PrescriptionStoragePort.PresignedUpload;
import bloodbuddy.backend.service.PrescriptionStoragePort.StoredObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PrescriptionServiceTest {

    private static final String VALID_KEY =
            "blood-requests/prescriptions/2026/12/10/550e8400-e29b-41d4-a716-446655440000.pdf";
    private static final long MB = 1024L * 1024L;

    @Mock
    private PrescriptionStoragePort storage;
    @Mock
    private BloodRequestPrescriptionRepository prescriptionRepository;

    private PrescriptionService service;

    @BeforeEach
    void setUp() {
        service = new PrescriptionService(storage, prescriptionRepository);
    }

    @Test
    void issuesSignedUploadsForImagesAndPdf() {
        when(storage.presignUpload(anyString(), anyString(), anyLong(), any()))
                .thenReturn(new PresignedUpload("https://s3/put", Map.of("Content-Type", "application/pdf")));

        List<PrescriptionUploadResponse> uploads = service.issueUploads(List.of(
                file("image/jpeg", 2 * MB),
                file("application/pdf", 3 * MB)));

        assertThat(uploads).hasSize(2);
        assertThat(uploads.get(0).getKey()).startsWith("blood-requests/prescriptions/").endsWith(".jpg");
        assertThat(uploads.get(1).getKey()).startsWith("blood-requests/prescriptions/").endsWith(".pdf");
        assertThat(uploads.get(0).getUploadUrl()).isEqualTo("https://s3/put");
    }

    @Test
    void rejectsUnsupportedTypesOversizedFilesAndTooManyFilesBeforeSigning() {
        assertThatThrownBy(() -> service.issueUploads(List.of(file("video/mp4", MB))))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.issueUploads(List.of(file("image/png", 6 * MB))))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("5 MB");
        assertThatThrownBy(() -> service.issueUploads(Collections.nCopies(6, file("image/png", MB))))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.issueUploads(List.of()))
                .isInstanceOf(BadRequestException.class);

        verify(storage, never()).presignUpload(anyString(), anyString(), anyLong(), any());
    }

    @Test
    void requiresAtLeastOnePrescriptionKeyAndRejectsDuplicatesOrTraversal() {
        assertThatThrownBy(() -> service.checkUploaded(List.of()))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.checkUploaded(null))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.checkUploaded(List.of(VALID_KEY, VALID_KEY)))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("twice");
        assertThatThrownBy(() -> service.checkUploaded(List.of("blood-requests/prescriptions/../secret.pdf")))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("Invalid prescription key");
    }

    @Test
    void acceptsUploadedFileAndRecordsS3Metadata() {
        when(storage.find(VALID_KEY)).thenReturn(Optional.of(new StoredObject("application/pdf", 2 * MB)));

        List<BloodRequestPrescription> prescriptions = service.checkUploaded(List.of(VALID_KEY));

        assertThat(prescriptions).singleElement().satisfies(p -> {
            assertThat(p.getS3Key()).isEqualTo(VALID_KEY);
            assertThat(p.getContentType()).isEqualTo("application/pdf");
            assertThat(p.getSizeBytes()).isEqualTo(2 * MB);
        });
    }

    @Test
    void rejectsMissingOrAlreadyAttachedOrInvalidStoredFile() {
        when(storage.find(VALID_KEY)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.checkUploaded(List.of(VALID_KEY)))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("not finished uploading");

        when(prescriptionRepository.existsByS3Key(VALID_KEY)).thenReturn(true);
        assertThatThrownBy(() -> service.checkUploaded(List.of(VALID_KEY)))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("already attached");

        when(prescriptionRepository.existsByS3Key(VALID_KEY)).thenReturn(false);
        when(storage.find(VALID_KEY)).thenReturn(Optional.of(new StoredObject("text/html", 100)));
        assertThatThrownBy(() -> service.checkUploaded(List.of(VALID_KEY)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void keepMarksObjectsAttachedAndViewIssuesSignedDownloadUrls() {
        BloodRequestPrescription prescription = new BloodRequestPrescription();
        prescription.setPrescriptionId(9L);
        prescription.setS3Key(VALID_KEY);
        prescription.setContentType("application/pdf");
        prescription.setSizeBytes(2 * MB);

        service.keep(List.of(prescription));
        verify(storage).markAttached(eq(VALID_KEY));

        BloodRequest request = new BloodRequest();
        request.addPrescription(prescription);
        when(storage.presignDownload(eq(VALID_KEY), any())).thenReturn("https://s3/get");

        List<PrescriptionResponse> responses = service.view(request);
        assertThat(responses).singleElement().satisfies(r -> {
            assertThat(r.getPrescriptionId()).isEqualTo(9L);
            assertThat(r.getContentType()).isEqualTo("application/pdf");
            assertThat(r.getSizeBytes()).isEqualTo(2 * MB);
            assertThat(r.getUrl()).isEqualTo("https://s3/get");
        });
    }

    private static PrescriptionUploadRequest.File file(String contentType, long sizeBytes) {
        PrescriptionUploadRequest.File file = new PrescriptionUploadRequest.File();
        file.setContentType(contentType);
        file.setSizeBytes(sizeBytes);
        return file;
    }
}
