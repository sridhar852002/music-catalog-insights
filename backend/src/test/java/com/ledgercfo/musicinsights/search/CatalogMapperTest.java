package com.ledgercfo.musicinsights.search;

import com.ledgercfo.musicinsights.search.dto.SearchDtos.CatalogItem;
import com.ledgercfo.musicinsights.search.dto.SearchDtos.ITunesResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class CatalogMapperTest {

    private final CatalogMapper mapper = new CatalogMapper();

    private static ITunesResult albumResult() {
        return new ITunesResult(
                1122782080L, null, 471744L,
                "Parachutes", null, "Coldplay", "Alternative",
                "2000-07-10T07:00:00Z", 10, null,
                new BigDecimal("9.99"), null,
                "https://is1-ssl.mzstatic.com/image/thumb/x/100x100bb.jpg",
                "https://music.apple.com/us/album/parachutes/1122782080",
                null, "USA", "notExplicit");
    }

    @Test
    @DisplayName("maps an album result onto the library schema")
    void mapsAlbum() {
        CatalogItem item = mapper.toCatalogItem(albumResult(), Set.of());

        assertThat(item.appleCatalogId()).isEqualTo(1122782080L);
        assertThat(item.title()).isEqualTo("Parachutes");
        assertThat(item.artistName()).isEqualTo("Coldplay");
        assertThat(item.genre()).isEqualTo("Alternative");
        assertThat(item.releaseDate()).isEqualTo(LocalDate.of(2000, 7, 10));
        assertThat(item.trackCount()).isEqualTo(10);
        assertThat(item.price()).isEqualByComparingTo("9.99");
        assertThat(item.savedInLibrary()).isFalse();
    }

    @Test
    @DisplayName("flags results already present in the caller's library")
    void flagsSavedItems() {
        CatalogItem item = mapper.toCatalogItem(albumResult(), Set.of(1122782080L));
        assertThat(item.savedInLibrary()).isTrue();
    }

    @Test
    @DisplayName("falls back to trackId and trackName for song results")
    void mapsSongResult() {
        ITunesResult song = new ITunesResult(
                null, 55555L, 999L, null, "Yellow", "Coldplay", "Alternative",
                "2000-06-26T07:00:00Z", null, 269000L, null, new BigDecimal("1.29"),
                null, null, "https://music.apple.com/track", "USA", "notExplicit");

        CatalogItem item = mapper.toCatalogItem(song, Set.of());

        assertThat(item.appleCatalogId()).isEqualTo(55555L);
        assertThat(item.title()).isEqualTo("Yellow");
        assertThat(item.durationMillis()).isEqualTo(269000L);
        assertThat(item.price()).isEqualByComparingTo("1.29");
        assertThat(item.viewUrl()).isEqualTo("https://music.apple.com/track");
    }

    @Test
    @DisplayName("upscales the 100x100 artwork token to 400x400")
    void upscalesArtwork() {
        assertThat(CatalogMapper.upscaleArtwork("https://x/100x100bb.jpg"))
                .isEqualTo("https://x/400x400bb.jpg");
        assertThat(CatalogMapper.upscaleArtwork(null)).isNull();
    }

    @Test
    @DisplayName("a malformed release date degrades to null instead of failing the search")
    void malformedReleaseDateIsNull() {
        assertThat(CatalogMapper.parseReleaseDate("not-a-date")).isNull();
        assertThat(CatalogMapper.parseReleaseDate("")).isNull();
        assertThat(CatalogMapper.parseReleaseDate(null)).isNull();
    }

    @Test
    @DisplayName("parses a plain yyyy-MM-dd release date")
    void parsesPlainDate() {
        assertThat(CatalogMapper.parseReleaseDate("1997-05-21"))
                .isEqualTo(LocalDate.of(1997, 5, 21));
    }
}
