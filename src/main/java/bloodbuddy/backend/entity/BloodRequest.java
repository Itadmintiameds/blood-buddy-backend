package bloodbuddy.backend.entity;

import bloodbuddy.backend.entity.masters.BloodComponents;
import bloodbuddy.backend.entity.masters.BloodGroup;
import bloodbuddy.backend.entity.masters.Hospital;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Table(name = "blood_request", indexes = {
        @Index(name = "idx_request_blood_group", columnList = "blood_group_id"),
        @Index(name = "idx_request_blood_component", columnList = "blood_component_id"),
        @Index(name = "idx_request_status_closed_units", columnList = "status, closed_units")
})
public class BloodRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "blood_request_id")
    private Long bloodRequestId;

    @Column(name = "recipient_name")
    private String recipientName;

    @Column(name = "mobile_number")
    private String mobileNumber;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "blood_component_id")
    @JsonIgnore
    private BloodComponents bloodComponent;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "blood_group_id")
    @JsonIgnore
    private BloodGroup bloodGroup;

    @Column(name = "required_units")
    private Long requiredUnits;

    /** Approximate number of units actually fulfilled when the request was closed. */
    @Column(name = "closed_units")
    private Long closedUnits;

    // @Column(name = "dob")
    // private LocalDate dob;

    @Column(name = "age")
    private Integer age;

    // Set when the recipient picked a listed hospital; null for a typed-in ("other") hospital.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "hospital_id")
    @JsonIgnore
    private Hospital hospital;

    @Column(name = "hospital_name")
    private String hospitalName;

    @Column(name = "address")
    private String address;

    @Column(name = "district")
    private String district;

    @Column(name = "city")
    private String city;

    @Column(name = "pincode")
    private String pincode;

    @Enumerated(EnumType.STRING)
    @Column(name = "status")
    private BloodRequestStatus status;

    @Column(name = "remarks")
    private String remarks;

    // When the person ticked the consent checkbox on the public form.
    @Column(name = "consent_accepted_at")
    private LocalDateTime consentAcceptedAt;

    // The exact consent wording (type + version) the requester accepted.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "consent_form_id")
    @JsonIgnore
    private ConsentForm consentForm;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "created_by")
    private String createdBy;

    @Column(name = "modified_at")
    private LocalDateTime modifiedAt;

    @Column(name = "modified_by")
    private String modifiedBy;

    // Prescription images/PDFs the recipient uploaded; saved and removed together with the request.
    @OneToMany(mappedBy = "bloodRequest", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("prescriptionId")
    @JsonIgnore
    private List<BloodRequestPrescription> prescriptions = new ArrayList<>();

    /** Attaches a prescription to this request, setting both sides of the relationship. */
    public void addPrescription(BloodRequestPrescription prescription) {
        prescription.setBloodRequest(this);
        prescriptions.add(prescription);
    }
}
