package com.ticketflow.eventservice.repos;

import com.ticketflow.eventservice.dto.EventSearchFilter;
import com.ticketflow.eventservice.entities.Event;
import com.ticketflow.eventservice.entities.EventStatus;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.data.jpa.domain.Specification;

public final class EventSpecifications {

    private EventSpecifications() {
    }

    public static Specification<Event> publicCatalog(EventSearchFilter filter) {
        return (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("status"), EventStatus.PUBLISHED));

            if (filter.query() != null) {
                String pattern = "%" + filter.query().toLowerCase(Locale.ROOT) + "%";
                Predicate titleMatch = cb.like(cb.lower(root.get("title")), pattern);
                Predicate summaryMatch = cb.like(cb.lower(cb.coalesce(root.get("summary"), "")), pattern);
                Predicate descMatch = cb.like(cb.lower(cb.coalesce(root.get("description"), "")), pattern);
                predicates.add(cb.or(titleMatch, summaryMatch, descMatch));
            }
            if (filter.venue() != null) {
                predicates.add(cb.equal(cb.lower(root.get("venue")), filter.venue().toLowerCase(Locale.ROOT)));
            }
            if (filter.category() != null) {
                predicates.add(cb.equal(cb.lower(root.get("category")), filter.category().toLowerCase(Locale.ROOT)));
            }
            if (filter.from() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("startsAt"), filter.from()));
            }
            if (filter.to() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("startsAt"), filter.to()));
            }
            if (filter.minPrice() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("price"), filter.minPrice()));
            }
            if (filter.maxPrice() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("price"), filter.maxPrice()));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
