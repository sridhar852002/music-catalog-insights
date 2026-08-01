package com.ledgercfo.musicinsights.ai;

import com.ledgercfo.musicinsights.ai.dto.AiDtos.LibraryQueryFilter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FallbackNlParserTest {

    private final FallbackNlParser parser = new FallbackNlParser();

    @Test
    @DisplayName("maps a decade to a full year range")
    void parsesDecade() {
        LibraryQueryFilter f = parser.parse("jazz albums from the 90s");
        assertThat(f.releasedFromYear()).isEqualTo(1990);
        assertThat(f.releasedToYear()).isEqualTo(1999);
        assertThat(f.genres()).containsExactly("Jazz");
    }

    @Test
    @DisplayName("maps a four-digit decade")
    void parsesFourDigitDecade() {
        LibraryQueryFilter f = parser.parse("rock from the 1970s");
        assertThat(f.releasedFromYear()).isEqualTo(1970);
        assertThat(f.releasedToYear()).isEqualTo(1979);
    }

    @Test
    @DisplayName("parses an explicit between-years range")
    void parsesBetweenYears() {
        LibraryQueryFilter f = parser.parse("albums between 2001 and 2010");
        assertThat(f.releasedFromYear()).isEqualTo(2001);
        assertThat(f.releasedToYear()).isEqualTo(2010);
    }

    @Test
    @DisplayName("parses open-ended after/before bounds")
    void parsesOpenBounds() {
        assertThat(parser.parse("anything after 2015").releasedFromYear()).isEqualTo(2015);
        assertThat(parser.parse("anything before 1980").releasedToYear()).isEqualTo(1980);
    }

    @Test
    @DisplayName("parses minimum track count")
    void parsesMinTrackCount() {
        assertThat(parser.parse("albums with at least 15 tracks").minTrackCount()).isEqualTo(15);
        assertThat(parser.parse("albums with 20+ tracks").minTrackCount()).isEqualTo(20);
    }

    @Test
    @DisplayName("parses maximum track count")
    void parsesMaxTrackCount() {
        assertThat(parser.parse("albums with fewer than 6 tracks").maxTrackCount()).isEqualTo(6);
    }

    @Test
    @DisplayName("parses a star-rating threshold")
    void parsesRating() {
        assertThat(parser.parse("show me 5 star albums").minRating()).isEqualTo(5);
        assertThat(parser.parse("albums rated at least 4 stars").minRating()).isEqualTo(4);
    }

    @Test
    @DisplayName("detects the unrated intent and does not also set a rating bound")
    void parsesUnrated() {
        LibraryQueryFilter f = parser.parse("which albums have I not rated yet");
        assertThat(f.unratedOnly()).isTrue();
        assertThat(f.minRating()).isNull();
    }

    @Test
    @DisplayName("extracts a quoted artist name after 'by'")
    void parsesQuotedArtist() {
        assertThat(parser.parse("albums by \"Daft Punk\"").artistContains()).isEqualTo("Daft Punk");
    }

    @Test
    @DisplayName("extracts a capitalised artist name after 'by'")
    void parsesCapitalisedArtist() {
        assertThat(parser.parse("albums by Miles Davis").artistContains()).isEqualTo("Miles Davis");
    }

    @Test
    @DisplayName("matches genre keywords on word boundaries only")
    void genreMatchingRespectsWordBoundaries() {
        // "popular" must not be read as the Pop genre, nor "rapture" as rap.
        assertThat(parser.parse("my most popular albums").genres()).isNull();
        assertThat(parser.parse("albums about rapture").genres()).isNull();
        assertThat(parser.parse("pop albums").genres()).containsExactly("Pop");
    }

    @Test
    @DisplayName("maps genre synonyms onto Apple's vocabulary")
    void mapsGenreSynonyms() {
        assertThat(parser.parse("indie records").genres()).containsExactly("Alternative");
        assertThat(parser.parse("hip-hop albums").genres()).containsExactly("Hip-Hop");
    }

    @Test
    @DisplayName("infers a sensible sort field and direction")
    void infersSort() {
        assertThat(parser.parse("my best albums").sortBy()).isEqualTo("userRating");
        assertThat(parser.parse("oldest releases").sortBy()).isEqualTo("releaseDate");
        assertThat(parser.parse("oldest releases").sortDirection()).isEqualTo("asc");
        assertThat(parser.parse("longest albums").sortBy()).isEqualTo("trackCount");
    }

    @Test
    @DisplayName("an unrecognisable question widens to the whole library rather than failing")
    void unrecognisedQuestionIsPermissive() {
        LibraryQueryFilter f = parser.parse("hmm what do you think");
        assertThat(f.genres()).isNull();
        assertThat(f.releasedFromYear()).isNull();
        assertThat(f.minRating()).isNull();
        assertThat(f.artistContains()).isNull();
    }

    @Test
    @DisplayName("handles null and blank input")
    void handlesEmptyInput() {
        assertThat(parser.parse(null).limit()).isNull();
        assertThat(parser.parse("  ").limit()).isNull();
    }
}
