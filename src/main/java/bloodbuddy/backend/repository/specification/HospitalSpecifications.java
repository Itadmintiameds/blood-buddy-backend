package bloodbuddy.backend.repository.specification;

import bloodbuddy.backend.dto.master.HospitalFilterRequest;
import bloodbuddy.backend.entity.masters.Hospital;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

/** Builds a dynamic {@link Specification} for the superadmin hospital listing; each filter applies only when supplied. */
public final class HospitalSpecifications {

    private HospitalSpecifications() {
    }

    public static Specification<Hospital> withFilters(HospitalFilterRequest filter) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (filter.getIsActive() != null) {
                predicates.add(cb.equal(root.get("isActive"), filter.getIsActive()));
            }

            if (filter.getAcceptsExternalBlood() != null) {
                predicates.add(cb.equal(root.get("acceptsExternalBlood"), filter.getAcceptsExternalBlood()));
            }

            List<String> cities = lowerCaseValues(filter.getCities());
            if (!cities.isEmpty()) {
                predicates.add(cb.lower(root.get("city")).in(cities));
            }

            List<String> districts = lowerCaseValues(filter.getDistricts());
            if (!districts.isEmpty()) {
                predicates.add(cb.lower(root.get("district")).in(districts));
            }

            if (StringUtils.hasText(filter.getSearch())) {
                String term = "%" + filter.getSearch().trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("hospitalName")), term),
                        cb.like(cb.lower(root.get("address")), term),
                        cb.like(cb.lower(root.get("city")), term),
                        cb.like(cb.lower(root.get("district")), term),
                        cb.like(cb.lower(root.get("pincode")), term)));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private static List<String> lowerCaseValues(List<String> values) {
        if (CollectionUtils.isEmpty(values)) {
            return List.of();
        }
        return values.stream()
                .filter(StringUtils::hasText)
                .map(value -> value.trim().toLowerCase())
                .toList();
    }
}
