package bloodbuddy.backend.service;

import bloodbuddy.backend.common.PagedResponse;
import bloodbuddy.backend.dto.master.HospitalFilterRequest;
import bloodbuddy.backend.dto.master.HospitalRequest;
import bloodbuddy.backend.dto.master.HospitalResponse;
import bloodbuddy.backend.entity.masters.Hospital;
import bloodbuddy.backend.exception.ConflictException;
import bloodbuddy.backend.repository.BloodRequestRepository;
import bloodbuddy.backend.repository.HospitalRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HospitalServiceTest {

    @Mock
    private HospitalRepository hospitalRepository;
    @Mock
    private BloodRequestRepository bloodRequestRepository;

    @Test
    @SuppressWarnings("unchecked")
    void listSortsByNameUnlessPageRequestSorts() {
        Page<Hospital> page = new PageImpl<>(List.of(hospital()));
        when(hospitalRepository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(page);

        PagedResponse<HospitalResponse> result = service().list(new HospitalFilterRequest(), PageRequest.of(1, 10));

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(hospitalRepository).findAll(any(Specification.class), pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isEqualTo(1);
        assertThat(pageable.getValue().getSort()).isEqualTo(Sort.by("hospitalName"));
        assertThat(result.getContent()).singleElement()
                .satisfies(h -> assertThat(h.getHospitalName()).isEqualTo("JSS Hospital, Mysore"));

        Pageable byPincode = PageRequest.of(0, 5, Sort.by("pincode"));
        service().list(new HospitalFilterRequest(), byPincode);
        verify(hospitalRepository).findAll(any(Specification.class), eq(byPincode));
    }

    @Test
    void createTrimsFieldsAndRejectsDuplicateName() {
        when(hospitalRepository.existsByHospitalNameIgnoreCase("City Hospital")).thenReturn(false);
        when(hospitalRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        HospitalResponse created = service().create(request("  City Hospital "), "admin");

        assertThat(created.getHospitalName()).isEqualTo("City Hospital");
        assertThat(created.getPincode()).isNull();
        assertThat(created.getAcceptsExternalBlood()).isFalse();

        when(hospitalRepository.existsByHospitalNameIgnoreCase("City Hospital")).thenReturn(true);
        assertThatThrownBy(() -> service().create(request("City Hospital"), "admin"))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void deleteRemovesUnusedHospital() {
        Hospital hospital = hospital();
        when(hospitalRepository.findById(7L)).thenReturn(Optional.of(hospital));
        when(bloodRequestRepository.existsByHospital_HospitalId(7L)).thenReturn(false);

        service().delete(7L);

        verify(hospitalRepository).delete(hospital);
    }

    @Test
    void deleteRefusesHospitalLinkedToRequests() {
        when(hospitalRepository.findById(7L)).thenReturn(Optional.of(hospital()));
        when(bloodRequestRepository.existsByHospital_HospitalId(7L)).thenReturn(true);

        assertThatThrownBy(() -> service().delete(7L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("deactivate it instead");
        verify(hospitalRepository, never()).delete(any(Hospital.class));
    }

    private HospitalService service() {
        return new HospitalService(hospitalRepository, bloodRequestRepository);
    }

    private static Hospital hospital() {
        Hospital hospital = new Hospital();
        hospital.setHospitalId(7L);
        hospital.setHospitalName("JSS Hospital, Mysore");
        return hospital;
    }

    private static HospitalRequest request(String name) {
        HospitalRequest request = new HospitalRequest();
        request.setHospitalName(name);
        request.setCity(" Mysuru ");
        request.setDistrict("Mysuru");
        request.setPincode("");
        request.setAcceptsExternalBlood(false);
        request.setIsActive(true);
        return request;
    }
}
