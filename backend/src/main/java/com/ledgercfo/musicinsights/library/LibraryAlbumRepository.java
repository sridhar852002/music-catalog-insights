package com.ledgercfo.musicinsights.library;

import com.ledgercfo.musicinsights.analytics.dto.CountByKey;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface LibraryAlbumRepository
        extends JpaRepository<LibraryAlbum, Long>, JpaSpecificationExecutor<LibraryAlbum> {

    Page<LibraryAlbum> findByUserId(Long userId, Pageable pageable);

    Optional<LibraryAlbum> findByIdAndUserId(Long id, Long userId);

    boolean existsByUserIdAndAppleCatalogId(Long userId, Long appleCatalogId);

    List<LibraryAlbum> findByUserIdOrderByCreatedAtDesc(Long userId);

    long countByUserId(Long userId);

    /*
     * The analytics aggregations run in the database rather than in Java: it keeps the
     * payload small and stays correct as a library grows past what we'd want to page
     * into memory. COALESCE folds NULL genres into an explicit "Unknown" bucket so the
     * pie chart total always equals the library size.
     */

    @Query("""
            SELECT COALESCE(a.genre, 'Unknown') AS key, COUNT(a) AS count
            FROM LibraryAlbum a
            WHERE a.user.id = :userId
            GROUP BY COALESCE(a.genre, 'Unknown')
            ORDER BY COUNT(a) DESC, COALESCE(a.genre, 'Unknown') ASC
            """)
    List<CountByKey> countByGenre(@Param("userId") Long userId);

    @Query("""
            SELECT a.artistName AS key, COUNT(a) AS count
            FROM LibraryAlbum a
            WHERE a.user.id = :userId
            GROUP BY a.artistName
            ORDER BY COUNT(a) DESC, a.artistName ASC
            """)
    List<CountByKey> countByArtist(@Param("userId") Long userId);

    @Query("""
            SELECT CAST(EXTRACT(YEAR FROM a.releaseDate) AS integer) AS year, COUNT(a) AS count
            FROM LibraryAlbum a
            WHERE a.user.id = :userId AND a.releaseDate IS NOT NULL
            GROUP BY CAST(EXTRACT(YEAR FROM a.releaseDate) AS integer)
            ORDER BY 1 ASC
            """)
    List<YearCount> countByReleaseYear(@Param("userId") Long userId);

    /** Projection for release-year aggregation. */
    interface YearCount {
        Integer getYear();

        long getCount();
    }
}
