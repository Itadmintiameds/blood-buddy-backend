package bloodbuddy.backend.controller;

import bloodbuddy.backend.common.ApiResponse;
import bloodbuddy.backend.dto.common.ConsentFormResponse;
import bloodbuddy.backend.dto.request.BloodRequestResponse;
import bloodbuddy.backend.dto.request.BloodRequestSubmission;
import bloodbuddy.backend.dto.request.PrescriptionUploadRequest;
import bloodbuddy.backend.dto.request.PrescriptionUploadResponse;
import bloodbuddy.backend.enums.ConsentType;
import bloodbuddy.backend.service.BloodRequestService;
import bloodbuddy.backend.service.ConsentService;
import bloodbuddy.backend.service.PrescriptionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/public/blood-requests")
public class PublicBloodRequestController {

    private final BloodRequestService bloodRequestService;
    private final ConsentService consentService;
    private final PrescriptionService prescriptionService;

    public PublicBloodRequestController(BloodRequestService bloodRequestService,
                                        ConsentService consentService,
                                        PrescriptionService prescriptionService) {
        this.bloodRequestService = bloodRequestService;
        this.consentService = consentService;
        this.prescriptionService = prescriptionService;
    }

    /** Consent wording the request form must display; its version is sent back on submit. */
    @GetMapping("/consent")
    public ResponseEntity<ApiResponse<ConsentFormResponse>> consent() {
        return ResponseEntity.ok(ApiResponse.success("Recipient consent form", consentService.getActive(ConsentType.RECIPIENT)));
    }

    /**
     * Step before submitting a blood request: one signed S3 PUT URL per prescription image/PDF.
     * The browser uploads each file straight to S3, then passes the returned keys in {@code prescriptionKeys}.
     */
    @PostMapping("/prescriptions/upload-urls")
    public ResponseEntity<ApiResponse<List<PrescriptionUploadResponse>>> issuePrescriptionUploads(
            @Valid @RequestBody PrescriptionUploadRequest request) {
        List<PrescriptionUploadResponse> uploads = prescriptionService.issueUploads(request.getFiles());
        return ResponseEntity.ok(ApiResponse.success("Prescription upload URLs issued", uploads));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<BloodRequestResponse>> submit(
            @Valid @RequestBody BloodRequestSubmission submission) {
        BloodRequestResponse response = bloodRequestService.submit(submission);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Blood request submitted", response));
    }
}
