package bloodbuddy.backend.service;

import bloodbuddy.backend.common.PagedResponse;
import bloodbuddy.backend.dto.centre.BloodCentreResponse;
import bloodbuddy.backend.dto.common.LocationOptionsResponse;
import bloodbuddy.backend.dto.donor.DonorResponse;
import bloodbuddy.backend.dto.request.BloodRequestDetailResponse;
import bloodbuddy.backend.dto.request.BloodRequestFilterRequest;
import bloodbuddy.backend.dto.request.BloodRequestStatsResponse;
import bloodbuddy.backend.dto.request.BloodRequestSummaryResponse;
import bloodbuddy.backend.dto.request.BloodRequestUpdateRequest;
import bloodbuddy.backend.dto.request.PrescriptionResponse;
import bloodbuddy.backend.entity.BloodDonorDetails;
import bloodbuddy.backend.entity.BloodRequest;
import bloodbuddy.backend.entity.BloodRequestCentre;
import bloodbuddy.backend.entity.BloodRequestDonation;
import bloodbuddy.backend.entity.BloodRequestStatus;
import bloodbuddy.backend.entity.masters.BloodComponents;
import bloodbuddy.backend.entity.masters.BloodGroup;
import bloodbuddy.backend.entity.masters.Hospital;
import bloodbuddy.backend.exception.BadRequestException;
import bloodbuddy.backend.exception.ResourceNotFoundException;
import bloodbuddy.backend.mapper.BloodCentreMapper;
import bloodbuddy.backend.mapper.BloodRequestMapper;
import bloodbuddy.backend.mapper.DonorMapper;
import bloodbuddy.backend.repository.BloodComponentsRepository;
import bloodbuddy.backend.repository.BloodDonorDetailsRepository;
import bloodbuddy.backend.repository.BloodGroupRepository;
import bloodbuddy.backend.repository.BloodRequestCentreRepository;
import bloodbuddy.backend.repository.BloodRequestDonationRepository;
import bloodbuddy.backend.repository.BloodRequestRepository;
import bloodbuddy.backend.repository.specification.BloodRequestSpecifications;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/** Superadmin management of blood requests: list, drill-in, record donations, and close. */
@Service
public class AdminBloodRequestService {

    private final BloodRequestRepository bloodRequestRepository;
    private final BloodRequestCentreRepository bloodRequestCentreRepository;
    private final BloodRequestDonationRepository bloodRequestDonationRepository;
    private final BloodDonorDetailsRepository bloodDonorDetailsRepository;
    private final BloodGroupRepository bloodGroupRepository;
    private final BloodComponentsRepository bloodComponentsRepository;
    private final MatchingService matchingService;
    private final PrescriptionService prescriptionService;
    private final HospitalService hospitalService;

    public AdminBloodRequestService(BloodRequestRepository bloodRequestRepository,
                                    BloodRequestCentreRepository bloodRequestCentreRepository,
                                    BloodRequestDonationRepository bloodRequestDonationRepository,
                                    BloodDonorDetailsRepository bloodDonorDetailsRepository,
                                    BloodGroupRepository bloodGroupRepository,
                                    BloodComponentsRepository bloodComponentsRepository,
                                    MatchingService matchingService,
                                    PrescriptionService prescriptionService,
                                    HospitalService hospitalService) {
        this.bloodRequestRepository = bloodRequestRepository;
        this.bloodRequestCentreRepository = bloodRequestCentreRepository;
        this.bloodRequestDonationRepository = bloodRequestDonationRepository;
        this.bloodDonorDetailsRepository = bloodDonorDetailsRepository;
        this.bloodGroupRepository = bloodGroupRepository;
        this.bloodComponentsRepository = bloodComponentsRepository;
        this.matchingService = matchingService;
        this.prescriptionService = prescriptionService;
        this.hospitalService = hospitalService;
    }

    @Transactional(readOnly = true)
    public List<BloodRequestSummaryResponse> listAll() {
        return bloodRequestRepository.findAll().stream()
                .map(BloodRequestMapper::toSummaryResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public PagedResponse<BloodRequestSummaryResponse> list(BloodRequestFilterRequest filter, Pageable pageable) {
        return PagedResponse.fromPage(
                bloodRequestRepository.findAll(BloodRequestSpecifications.withFilters(filter), pageable)
                        .map(BloodRequestMapper::toSummaryResponse));
    }

    @Transactional(readOnly = true)
    public LocationOptionsResponse getLocationOptions() {
        return LocationOptionsResponse.builder()
                .cities(bloodRequestRepository.findDistinctCities())
                .districts(bloodRequestRepository.findDistinctDistricts())
                .build();
    }

    /** Statuses treated as "open" (still being worked) on the dashboard. */
    private static final List<BloodRequestStatus> OPEN_STATUSES =
            List.of(BloodRequestStatus.CENTRES_FOUND, BloodRequestStatus.NO_CENTRES_FOUND);

    /** Statuses treated as "closed" (fully or partially fulfilled) on the dashboard. */
    private static final List<BloodRequestStatus> CLOSED_STATUSES =
            List.of(BloodRequestStatus.CLOSED, BloodRequestStatus.PARTIALLY_CLOSED);

    @Transactional(readOnly = true)
    public BloodRequestStatsResponse getStats() {
        return BloodRequestStatsResponse.builder()
                .totalRequests(bloodRequestRepository.count())
                .openRequests(bloodRequestRepository.countByStatusIn(OPEN_STATUSES))
                .closedRequests(bloodRequestRepository.countByStatusIn(CLOSED_STATUSES))
                .closedUnits(bloodRequestRepository.sumClosedUnitsByStatusIn(CLOSED_STATUSES))
                .build();
    }

    @Transactional(readOnly = true)
    public BloodRequestDetailResponse getDetail(Long bloodRequestId) {
        BloodRequest request = requireRequest(bloodRequestId);
        return toDetail(request);
    }

    /**
     * Minimum gap (days) between two donations by the same donor. Whole-blood donors must wait
     * ~3 months before donating again; this also drives which donors are offered as candidates.
     */
    private static final int DONATION_ELIGIBILITY_GAP_DAYS = 90;

    // Donor candidates are only relevant for components fulfilled by individual donors. The cap is
    // the maximum units a single request of that component can draw from donors (one donor ~ one
    // unit): 6 for PRBC, 3 for Whole Blood. Other components are not fulfilled from the donor list.
    private static final int PRBC_MAX_DONORS = 6;
    private static final int WHOLE_BLOOD_MAX_DONORS = 3;

    /** Log a donor who agreed to and donated for this request. */
    @Transactional
    public BloodRequestDetailResponse recordDonation(Long bloodRequestId, Long bloodDonorDetailsId, String actor) {
        BloodRequest request = requireRequest(bloodRequestId);
        BloodDonorDetails donor = bloodDonorDetailsRepository.findById(bloodDonorDetailsId)
                .orElseThrow(() -> new ResourceNotFoundException("Donor not found: " + bloodDonorDetailsId));

        // Same donor cannot be recorded twice for one request.
        if (bloodRequestDonationRepository
                .existsByBloodRequest_BloodRequestIdAndBloodDonorDetails_BloodDonorDetailsId(
                        bloodRequestId, bloodDonorDetailsId)) {
            throw new BadRequestException("This donor is already recorded for this request");
        }

        // Enforce the eligibility gap: block if the donor donated within the last N days.
        LocalDate today = LocalDate.now();
        LocalDate lastDonation = donor.getLastBloodDonationDate();
        if (lastDonation != null && lastDonation.isAfter(today.minusDays(DONATION_ELIGIBILITY_GAP_DAYS))) {
            LocalDate nextEligible = lastDonation.plusDays(DONATION_ELIGIBILITY_GAP_DAYS);
            throw new BadRequestException(
                    "Donor last donated on " + lastDonation + " and is not eligible until " + nextEligible);
        }

        LocalDateTime donatedAt = LocalDateTime.now();

        BloodRequestDonation donation = new BloodRequestDonation();
        donation.setBloodRequest(request);
        donation.setBloodDonorDetails(donor);
        donation.setDonatedAt(donatedAt);
        donation.setCreatedBy(actor);
        bloodRequestDonationRepository.save(donation);

        // Recording a donation means the donor just donated, so refresh their last donation date.
        donor.setLastBloodDonationDate(donatedAt.toLocalDate());
        donor.setModifiedAt(donatedAt);
        donor.setModifiedBy(actor);
        bloodDonorDetailsRepository.save(donor);

        return toDetail(request);
    }

    /**
     * Admin edits a request. When an open request's matching inputs (blood group, component, or
     * location) change, its matched centres are recomputed and the recipient is sent the new
     * centre details — the original match was for different blood or a different place.
     * Closed (fully or partially) requests are final and cannot be edited; cancelled requests
     * just store the new values.
     */
    @Transactional
    public BloodRequestDetailResponse update(Long bloodRequestId, BloodRequestUpdateRequest update, String actor) {
        BloodRequest request = requireRequest(bloodRequestId);
        if (CLOSED_STATUSES.contains(request.getStatus())) {
            throw new BadRequestException("A closed request cannot be edited");
        }
        BloodGroup bloodGroup = bloodGroupRepository.findById(update.getBloodGroupId())
                .orElseThrow(() -> new ResourceNotFoundException("Blood group not found: " + update.getBloodGroupId()));
        BloodComponents bloodComponent = bloodComponentsRepository.findById(update.getBloodComponentId())
                .orElseThrow(() -> new ResourceNotFoundException("Blood component not found: " + update.getBloodComponentId()));
        Hospital hospital = hospitalService.findSelectable(update.getHospitalId(), request.getHospital());

        // A hospital change can switch the request into or out of own-blood-bank (no centres) handling.
        boolean matchingInputsChanged =
                !Objects.equals(hospitalId(request.getHospital()), hospitalId(hospital))
                        || !Objects.equals(request.getBloodGroup().getBloodGroupId(), bloodGroup.getBloodGroupId())
                        || !Objects.equals(request.getBloodComponent().getBloodComponentId(),
                                bloodComponent.getBloodComponentId())
                        || !Objects.equals(request.getPincode(), update.getPincode())
                        || !Objects.equals(request.getCity(), update.getCity())
                        || !Objects.equals(request.getDistrict(), update.getDistrict());

        request.setBloodGroup(bloodGroup);
        request.setBloodComponent(bloodComponent);
        request.setRecipientName(update.getRecipientName());
        request.setMobileNumber(update.getMobileNumber());
        request.setRequiredUnits(update.getRequiredUnits());
        request.setAge(update.getAge());
        request.setHospital(hospital);
        request.setHospitalName(hospital != null ? hospital.getHospitalName() : update.getHospitalName());
        request.setAddress(update.getAddress());
        request.setCity(update.getCity());
        request.setDistrict(update.getDistrict());
        request.setPincode(update.getPincode());
        if (matchingInputsChanged && OPEN_STATUSES.contains(request.getStatus())) {
            bloodRequestCentreRepository.deleteByBloodRequest_BloodRequestId(bloodRequestId);
            // Flush the deletes first: Hibernate otherwise orders inserts before deletes, so a
            // centre that matches again would be inserted alongside its stale row.
            bloodRequestCentreRepository.flush();
            int matchedCentres = matchingService.matchAndNotify(request);
            request.setStatus(matchedCentres > 0
                    ? BloodRequestStatus.CENTRES_FOUND
                    : BloodRequestStatus.NO_CENTRES_FOUND);
        }
        request.setModifiedAt(LocalDateTime.now());
        request.setModifiedBy(actor);
        return toDetail(request);
    }

    /** Admin closes the request after following up with the recipient. */
    @Transactional
    public BloodRequestDetailResponse close(Long bloodRequestId, String remarks, Long closedUnits, String actor) {
        BloodRequest request = requireRequest(bloodRequestId);
        if (CLOSED_STATUSES.contains(request.getStatus())) {
            throw new BadRequestException("Request is already closed");
        }
        if (remarks != null) {
            request.setRemarks(remarks);
        }
        if (closedUnits != null) {
            if (closedUnits < 0) {
                throw new BadRequestException("Closed units cannot be negative");
            }
            if (request.getRequiredUnits() != null && closedUnits > request.getRequiredUnits()) {
                throw new BadRequestException(
                        "Closed units (" + closedUnits + ") cannot exceed required units ("
                                + request.getRequiredUnits() + ")");
            }
            request.setClosedUnits(closedUnits);
        }
        // Partially closed when fewer units were fulfilled than required; otherwise fully closed.
        request.setStatus(isPartiallyFulfilled(request)
                ? BloodRequestStatus.PARTIALLY_CLOSED
                : BloodRequestStatus.CLOSED);
        request.setModifiedAt(LocalDateTime.now());
        request.setModifiedBy(actor);
        return toDetail(request);
    }

    private boolean isPartiallyFulfilled(BloodRequest request) {
        Long required = request.getRequiredUnits();
        Long closed = request.getClosedUnits();
        return required != null && closed != null && closed < required;
    }

    private BloodRequestDetailResponse toDetail(BloodRequest request) {
        List<BloodCentreResponse> matchedCentres = bloodRequestCentreRepository
                .findByBloodRequest_BloodRequestId(request.getBloodRequestId()).stream()
                .map(BloodRequestCentre::getBloodCentre)
                .map(BloodCentreMapper::toResponse)
                .toList();

        List<DonorResponse> donatedBy = bloodRequestDonationRepository
                .findByBloodRequest_BloodRequestId(request.getBloodRequestId()).stream()
                .map(BloodRequestDonation::getBloodDonorDetails)
                .map(DonorMapper::toResponse)
                .toList();

        List<DonorResponse> donorCandidates = resolveDonorCandidates(request);
        List<PrescriptionResponse> prescriptions = prescriptionService.view(request);

        return BloodRequestMapper.toDetailResponse(request, matchedCentres, donatedBy, donorCandidates, prescriptions);
    }

    /**
     * Donor candidates to offer for a request. Only surfaced when no centre had stock, only for
     * donor-fulfilled components (PRBC / Whole Blood), and capped at the request's required units
     * bounded by the component's maximum (6 PRBC / 3 Whole Blood). Empty for every other case.
     */
    private List<DonorResponse> resolveDonorCandidates(BloodRequest request) {
        if (request.getStatus() != BloodRequestStatus.NO_CENTRES_FOUND) {
            return List.of();
        }

        int componentMax = maxDonorsForComponent(request.getBloodComponent());
        if (componentMax == 0) {
            return List.of();
        }

        int limit = componentMax;
        Long required = request.getRequiredUnits();
        if (required != null && required < componentMax) {
            limit = required.intValue();
        }
        if (limit <= 0) {
            return List.of();
        }

        LocalDate today = LocalDate.now();
        return bloodDonorDetailsRepository.findCandidateDonors(
                        request.getBloodGroup().getBloodGroupId(),
                        request.getPincode(),
                        request.getCity(),
                        request.getDistrict(),
                        today,
                        today.minusDays(DONATION_ELIGIBILITY_GAP_DAYS),
                        PageRequest.of(0, limit)).stream()
                .map(DonorMapper::toResponse)
                .toList();
    }

    /** Max donors to offer for a component: 6 for PRBC, 3 for Whole Blood, 0 (none) otherwise. */
    private int maxDonorsForComponent(BloodComponents component) {
        if (component == null || component.getBloodComponentName() == null) {
            return 0;
        }
        String name = component.getBloodComponentName().toLowerCase();
        if (name.contains("prbc") || name.contains("packed red")) {
            return PRBC_MAX_DONORS;
        }
        if (name.contains("whole blood")) {
            return WHOLE_BLOOD_MAX_DONORS;
        }
        return 0;
    }

    private BloodRequest requireRequest(Long bloodRequestId) {
        return bloodRequestRepository.findById(bloodRequestId)
                .orElseThrow(() -> new ResourceNotFoundException("Blood request not found: " + bloodRequestId));
    }

    private static Long hospitalId(Hospital hospital) {
        return hospital != null ? hospital.getHospitalId() : null;
    }
}
