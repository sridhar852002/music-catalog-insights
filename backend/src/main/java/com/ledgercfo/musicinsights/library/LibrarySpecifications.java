package com.ledgercfo.musicinsights.library;

import com.ledgercfo.musicinsights.ai.dto.AiDtos.LibraryQueryFilter;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Translates a validated {@link LibraryQueryFilter} into a JPA {@link Specification}.
 *
 * <p>This is the only place a model-produced query plan becomes a database query, and it
 * does so through the Criteria API: every value the model supplied lands as a bound
 * parameter, never as query text. The user-id predicate is applied unconditionally and
 * first, so no filter &mdash; however wrong &mdash; can widen the result set beyond the
 * caller's own rows.
 */
public final class LibrarySpecifications {

    /** Escape character declared on every LIKE, so wildcards in user text stay literal. */
    private static final char LIKE_ESCAPE = '\\';

    private LibrarySpecifications() {
    }

    public static Specification<LibraryAlbum> forUserWithFilter(Long userId,
                                                                LibraryQueryFilter filter) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            // Non-negotiable tenancy predicate.
            predicates.add(cb.equal(root.get("user").get("id"), userId));

            if (filter == null) {
                return cb.and(predicates.toArray(Predicate[]::new));
            }

            if (hasText(filter.titleContains())) {
                predicates.add(contains(cb, root.get("title"), filter.titleContains()));
            }

            if (hasText(filter.artistContains())) {
                predicates.add(contains(cb, root.get("artistName"), filter.artistContains()));
            }

            if (filter.genres() != null && !filter.genres().isEmpty()) {
                /*
                 * Genre is matched with LIKE rather than equality because the model tends
                 * to say "rock" where Apple's taxonomy says "Alternative Rock" or
                 * "Hard Rock". Any of the listed genres may match.
                 */
                List<Predicate> genrePredicates = filter.genres().stream()
                        .filter(LibrarySpecifications::hasText)
                        .map(g -> contains(cb, root.get("genre"), g))
                        .toList();

                if (!genrePredicates.isEmpty()) {
                    predicates.add(cb.or(genrePredicates.toArray(Predicate[]::new)));
                }
            }

            if (filter.releasedFromYear() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("releaseDate"),
                        LocalDate.of(filter.releasedFromYear(), 1, 1)));
            }

            if (filter.releasedToYear() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("releaseDate"),
                        LocalDate.of(filter.releasedToYear(), 12, 31)));
            }

            if (filter.minTrackCount() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("trackCount"),
                        filter.minTrackCount()));
            }

            if (filter.maxTrackCount() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("trackCount"),
                        filter.maxTrackCount()));
            }

            if (Boolean.TRUE.equals(filter.unratedOnly())) {
                predicates.add(cb.isNull(root.get("userRating")));
            } else {
                if (filter.minRating() != null) {
                    predicates.add(cb.greaterThanOrEqualTo(root.get("userRating"),
                            filter.minRating().shortValue()));
                }
                if (filter.maxRating() != null) {
                    predicates.add(cb.lessThanOrEqualTo(root.get("userRating"),
                            filter.maxRating().shortValue()));
                }
            }

            if (hasText(filter.notesContains())) {
                predicates.add(contains(cb, root.get("userNotes"), filter.notesContains()));
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    /** Case-insensitive "contains", with LIKE metacharacters in the term neutralised. */
    private static Predicate contains(CriteriaBuilder cb, Path<String> path, String value) {
        String escaped = value.trim().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return cb.like(cb.lower(path), "%" + escaped + "%", LIKE_ESCAPE);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
