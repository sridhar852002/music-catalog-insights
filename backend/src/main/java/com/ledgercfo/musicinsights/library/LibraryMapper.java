package com.ledgercfo.musicinsights.library;

import com.ledgercfo.musicinsights.library.dto.LibraryDtos.LibraryAlbumResponse;
import org.springframework.stereotype.Component;

@Component
public class LibraryMapper {

    public LibraryAlbumResponse toResponse(LibraryAlbum album) {
        return new LibraryAlbumResponse(
                album.getId(),
                album.getAppleCatalogId(),
                album.getTitle(),
                album.getArtistName(),
                album.getGenre(),
                album.getReleaseDate(),
                album.getTrackCount(),
                album.getCollectionPrice(),
                album.getArtworkUrl(),
                album.getUserRating(),
                album.getUserNotes(),
                album.getCreatedAt(),
                album.getUpdatedAt());
    }
}
