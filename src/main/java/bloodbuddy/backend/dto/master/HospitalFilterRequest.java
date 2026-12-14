package bloodbuddy.backend.dto.master;

import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * Optional filters for the superadmin hospital listing; a null or blank value means "do not filter
 * on this". Bound from query parameters.
 */
@Getter
@Setter
public class HospitalFilterRequest {

    /** Active/inactive status; null means both. */
    private Boolean isActive;

    /** Whether the hospital accepts blood from other centres; null means both. */
    private Boolean acceptsExternalBlood;

    /** Match hospitals in any of these cities (exact, case-insensitive). */
    private List<String> cities;

    /** Match hospitals in any of these districts (exact, case-insensitive). */
    private List<String> districts;

    /** Free-text search across name, address, city, district and pincode. */
    private String search;
}
