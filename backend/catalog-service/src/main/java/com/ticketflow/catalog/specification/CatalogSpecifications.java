package com.ticketflow.catalog.specification;

import com.ticketflow.catalog.model.Movie;
import com.ticketflow.catalog.model.Show;
import com.ticketflow.common.enums.ScreenFormat;
import com.ticketflow.common.enums.ShowStatus;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Dynamic JPA Specifications for multi-criteria catalog filtering.
 */
public final class CatalogSpecifications {

    private CatalogSpecifications() {
    }

    public static Specification<Movie> movieFilter(String query, String genre, String language, Boolean trending) {
        return (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            // Only active movies (or legacy rows where isActive is null)
            predicates.add(cb.or(cb.isTrue(root.get("isActive")), cb.isNull(root.get("isActive"))));

            if (query != null && !query.isBlank()) {
                String pattern = "%" + query.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("title")), pattern),
                        cb.like(cb.lower(root.get("description")), pattern)
                ));
            }

            if (genre != null && !genre.isBlank()) {
                String genrePattern = "%" + genre.trim().toLowerCase() + "%";
                predicates.add(cb.like(cb.lower(root.get("genre")), genrePattern));
            }

            if (language != null && !language.isBlank()) {
                String langPattern = "%" + language.trim().toLowerCase() + "%";
                predicates.add(cb.like(cb.lower(root.get("language")), langPattern));
            }

            if (trending != null) {
                predicates.add(cb.equal(root.get("isTrending"), trending));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    public static Specification<Show> showFilter(
            Long movieId,
            Long theatreId,
            String city,
            LocalDate date,
            ScreenFormat format,
            BigDecimal maxPrice) {
        return (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            // Exclude cancelled shows
            predicates.add(cb.or(
                    cb.notEqual(root.get("status"), ShowStatus.CANCELLED),
                    cb.isNull(root.get("status"))
            ));

            if (movieId != null) {
                predicates.add(cb.equal(root.get("movieId"), movieId));
            }

            if (theatreId != null) {
                predicates.add(cb.equal(root.get("theatreId"), theatreId));
            }

            if (city != null && !city.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("city")), city.trim().toLowerCase()));
            }

            if (date != null) {
                predicates.add(cb.equal(root.get("showDate"), date));
            }

            if (format != null) {
                predicates.add(cb.equal(root.get("screenFormat"), format));
            }

            if (maxPrice != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("basePrice"), maxPrice));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
