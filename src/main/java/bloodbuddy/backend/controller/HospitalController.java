package bloodbuddy.backend.controller;

import bloodbuddy.backend.common.ApiResponse;
import bloodbuddy.backend.common.PagedResponse;
import bloodbuddy.backend.dto.common.LocationOptionsResponse;
import bloodbuddy.backend.dto.master.HospitalFilterRequest;
import bloodbuddy.backend.dto.master.HospitalRequest;
import bloodbuddy.backend.dto.master.HospitalResponse;
import bloodbuddy.backend.security.CustomUserDetails;
import bloodbuddy.backend.service.HospitalService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Superadmin management of the hospitals listed on the recipient form, including whether a
 * hospital accepts blood from other blood centres. The public list is under /public/masters/hospitals.
 */
@RestController
@RequestMapping("/hospitals")
@PreAuthorize("hasRole('SUPERADMIN')")
public class HospitalController {

    private final HospitalService hospitalService;

    public HospitalController(HospitalService hospitalService) {
        this.hospitalService = hospitalService;
    }

    /** One page of hospitals, filtered by status, blood policy, city, district and free-text search; sorted by name by default. */
    @GetMapping("/paginated")
    public ResponseEntity<ApiResponse<PagedResponse<HospitalResponse>>> listHospitalsPaginated(
            @ModelAttribute HospitalFilterRequest filter, Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success("Hospitals fetched", hospitalService.list(filter, pageable)));
    }

    @GetMapping("/locations")
    public ResponseEntity<ApiResponse<LocationOptionsResponse>> locationOptions() {
        return ResponseEntity.ok(ApiResponse.success("Location options fetched",
                hospitalService.getLocationOptions()));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<HospitalResponse>> createHospital(
            @Valid @RequestBody HospitalRequest request,
            @AuthenticationPrincipal CustomUserDetails principal) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Hospital created",
                hospitalService.create(request, principal.getUsername())));
    }

    @PutMapping("/{hospitalId}")
    public ResponseEntity<ApiResponse<HospitalResponse>> updateHospital(
            @PathVariable Long hospitalId,
            @Valid @RequestBody HospitalRequest request,
            @AuthenticationPrincipal CustomUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.success("Hospital updated",
                hospitalService.update(hospitalId, request, principal.getUsername())));
    }

    /** Only for a hospital no blood request uses (409 otherwise; deactivate it instead). */
    @DeleteMapping("/{hospitalId}")
    public ResponseEntity<ApiResponse<Void>> deleteHospital(@PathVariable Long hospitalId) {
        hospitalService.delete(hospitalId);
        return ResponseEntity.ok(ApiResponse.success("Hospital deleted"));
    }
}
