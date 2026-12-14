package bloodbuddy.backend.entity.masters;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Hospital a recipient can pick on the blood request form. Hospitals with
 * {@code acceptsExternalBlood = false} only use blood from their own blood bank, so requests for
 * them skip centre matching and go to donor outreach.
 */
@Entity
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Table(name = "hospitals")
public class Hospital {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "hospital_id")
    private Long hospitalId;

    @Column(name = "hospital_name", nullable = false, unique = true)
    private String hospitalName;

    @Column(name = "address")
    private String address;

    @Column(name = "city", nullable = false)
    private String city;

    @Column(name = "district", nullable = false)
    private String district;

    @Column(name = "pincode", length = 6)
    private String pincode;

    @Column(name = "accepts_external_blood", nullable = false, columnDefinition = "BOOLEAN DEFAULT TRUE")
    private Boolean acceptsExternalBlood;

    @Column(name = "is_active", columnDefinition = "BOOLEAN DEFAULT TRUE")
    private Boolean isActive;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "created_by")
    private String createdBy;

    @Column(name = "modified_at")
    private LocalDateTime modifiedAt;

    @Column(name = "modified_by")
    private String modifiedBy;

    /** True when requests for this hospital must not be matched with or sent blood centre details. */
    public boolean usesOwnBloodBankOnly() {
        return Boolean.FALSE.equals(acceptsExternalBlood);
    }
}
