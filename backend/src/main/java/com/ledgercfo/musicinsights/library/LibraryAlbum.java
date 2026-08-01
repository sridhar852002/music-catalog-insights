package com.ledgercfo.musicinsights.library;

import com.ledgercfo.musicinsights.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * An album the user has saved into their own library.
 *
 * <p>Catalog fields (title, artist, genre, ...) are snapshotted from iTunes at save
 * time; {@code userRating} and {@code userNotes} are owned by the user and are the only
 * fields {@code PUT /api/library/{id}} is allowed to change.
 */
@Entity
@Table(name = "library_albums")
@EntityListeners(AuditingEntityListener.class)
public class LibraryAlbum {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "apple_catalog_id", nullable = false)
    private Long appleCatalogId;

    @Column(nullable = false)
    private String title;

    @Column(name = "artist_name", nullable = false)
    private String artistName;

    private String genre;

    @Column(name = "release_date")
    private LocalDate releaseDate;

    @Column(name = "track_count")
    private Integer trackCount;

    @Column(name = "collection_price")
    private BigDecimal collectionPrice;

    @Column(name = "artwork_url")
    private String artworkUrl;

    @Column(name = "user_rating")
    private Short userRating;

    @Column(name = "user_notes", columnDefinition = "text")
    private String userNotes;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected LibraryAlbum() {
        // for JPA
    }

    public LibraryAlbum(User user, Long appleCatalogId, String title, String artistName) {
        this.user = user;
        this.appleCatalogId = appleCatalogId;
        this.title = title;
        this.artistName = artistName;
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public Long getAppleCatalogId() {
        return appleCatalogId;
    }

    public String getTitle() {
        return title;
    }

    public String getArtistName() {
        return artistName;
    }

    public String getGenre() {
        return genre;
    }

    public void setGenre(String genre) {
        this.genre = genre;
    }

    public LocalDate getReleaseDate() {
        return releaseDate;
    }

    public void setReleaseDate(LocalDate releaseDate) {
        this.releaseDate = releaseDate;
    }

    public Integer getTrackCount() {
        return trackCount;
    }

    public void setTrackCount(Integer trackCount) {
        this.trackCount = trackCount;
    }

    public BigDecimal getCollectionPrice() {
        return collectionPrice;
    }

    public void setCollectionPrice(BigDecimal collectionPrice) {
        this.collectionPrice = collectionPrice;
    }

    public String getArtworkUrl() {
        return artworkUrl;
    }

    public void setArtworkUrl(String artworkUrl) {
        this.artworkUrl = artworkUrl;
    }

    public Short getUserRating() {
        return userRating;
    }

    public void setUserRating(Short userRating) {
        this.userRating = userRating;
    }

    public String getUserNotes() {
        return userNotes;
    }

    public void setUserNotes(String userNotes) {
        this.userNotes = userNotes;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
