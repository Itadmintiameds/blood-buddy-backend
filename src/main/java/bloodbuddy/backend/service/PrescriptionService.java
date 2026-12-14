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
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Manages prescription images and PDFs attached to recipient blood requests. The browser uploads
 * each file straight to S3 with a URL signed here ({@link #issueUploads}); the blood request
 * submission then supplies the uploaded keys, which are verified against S3 ({@link #checkUploaded})
 * and marked attached once the request is saved ({@link #keep}).
 */
@Service
@RequiredArgsConstructor
public class PrescriptionService {

    public static final int MAX_FILES = 5;
    public static final long MAX_FILE_BYTES = 5L * 1024 * 1024;

    private static final String KEY_PREFIX = "blood-requests/prescriptions/";
    private static final DateTimeFormatter DATE_PATH = DateTimeFormatter.ofPattern("yyyy/MM/dd");
    private static final Pattern SAFE_KEY = Pattern.compile(
            "^blood-requests/prescriptions/\\d{4}/\\d{2}/\\d{2}/[0-9a-fA-F-]{36}\\.(jpg|png|webp|pdf)$");

    private static final Map<String, String> EXTENSION_BY_TYPE = Map.of(
            "image/jpeg", "jpg",
            "image/png", "png",
            "image/webp", "webp",
            "application/pdf", "pdf");

    private static final Duration UPLOAD_URL_TTL = Duration.ofMinutes(10);
    private static final Duration VIEW_URL_TTL = Duration.ofMinutes(15);

    private final PrescriptionStoragePort storage;
    private final BloodRequestPrescriptionRepository prescriptionRepository;

    /** Issues one presigned S3 PUT URL per requested prescription file. */
    public List<PrescriptionUploadResponse> issueUploads(List<PrescriptionUploadRequest.File> files) {
        if (files == null || files.isEmpty()) {
            throw new BadRequestException("At least one prescription file is required");
        }
        if (files.size() > MAX_FILES) {
            throw new BadRequestException("At most " + MAX_FILES + " prescription files can be attached");
        }

        String dateFolder = LocalDate.now().format(DATE_PATH);
        Instant expiresAt = Instant.now().plus(UPLOAD_URL_TTL);

        return files.stream().map(file -> {
            String contentType = checkFile(file.getContentType(), file.getSizeBytes());
            String key = KEY_PREFIX + dateFolder + "/" + UUID.randomUUID() + "." + EXTENSION_BY_TYPE.get(contentType);
            PresignedUpload upload = storage.presignUpload(key, contentType, file.getSizeBytes(), UPLOAD_URL_TTL);
            return PrescriptionUploadResponse.builder()
                    .key(key)
                    .uploadUrl(upload.url())
                    .headers(upload.requiredHeaders())
                    .expiresAt(expiresAt)
                    .build();
        }).toList();
    }

    /**
     * Verifies every submitted prescription key before the blood request is saved: non-empty,
     * within the file limit, no duplicates, valid server-issued key shape, not already attached to
     * another request, present in S3, and within allowed type/size limits.
     */
    public List<BloodRequestPrescription> checkUploaded(List<String> keys) {
        if (keys == null || keys.isEmpty()) {
            throw new BadRequestException("At least one prescription file is required");
        }
        if (keys.size() > MAX_FILES) {
            throw new BadRequestException("At most " + MAX_FILES + " prescription files can be attached");
        }
        if (new HashSet<>(keys).size() != keys.size()) {
            throw new BadRequestException("The same prescription file is attached twice");
        }

        return keys.stream().map(key -> {
            if (key == null || !SAFE_KEY.matcher(key).matches()) {
                throw new BadRequestException("Invalid prescription key: " + key);
            }
            if (prescriptionRepository.existsByS3Key(key)) {
                throw new BadRequestException("Prescription file " + key + " is already attached to another request");
            }
            StoredObject stored = storage.find(key).orElseThrow(() ->
                    new BadRequestException("Prescription file " + key + " has not finished uploading"));
            String contentType = checkFile(stored.contentType(), stored.sizeBytes());

            BloodRequestPrescription prescription = new BloodRequestPrescription();
            prescription.setS3Key(key);
            prescription.setContentType(contentType);
            prescription.setSizeBytes(stored.sizeBytes());
            return prescription;
        }).toList();
    }

    /** Retags saved prescription objects from {@code pending} to {@code attached} so S3 retains them. */
    public void keep(List<BloodRequestPrescription> prescriptions) {
        prescriptions.forEach(p -> storage.markAttached(p.getS3Key()));
    }

    /** Builds superadmin-viewable prescription entries with short-lived signed GET URLs. */
    public List<PrescriptionResponse> view(BloodRequest request) {
        return request.getPrescriptions().stream()
                .map(p -> PrescriptionResponse.builder()
                        .prescriptionId(p.getPrescriptionId())
                        .contentType(p.getContentType())
                        .sizeBytes(p.getSizeBytes())
                        .url(storage.presignDownload(p.getS3Key(), VIEW_URL_TTL))
                        .build())
                .toList();
    }

    private static String checkFile(String rawContentType, long sizeBytes) {
        String contentType = normalizeContentType(rawContentType);
        if (contentType == null || !EXTENSION_BY_TYPE.containsKey(contentType)) {
            throw new BadRequestException("Only JPEG, PNG, WebP images or PDF files are allowed for prescriptions");
        }
        if (sizeBytes <= 0 || sizeBytes > MAX_FILE_BYTES) {
            throw new BadRequestException("Prescription files must be at most "
                    + (MAX_FILE_BYTES / (1024 * 1024)) + " MB");
        }
        return contentType;
    }

    private static String normalizeContentType(String rawContentType) {
        if (rawContentType == null) {
            return null;
        }
        int semicolon = rawContentType.indexOf(';');
        String base = semicolon >= 0 ? rawContentType.substring(0, semicolon) : rawContentType;
        return base.trim().toLowerCase(Locale.ROOT);
    }
}
