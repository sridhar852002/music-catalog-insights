package com.ledgercfo.musicinsights.library;

import com.ledgercfo.musicinsights.common.ApiException;
import com.ledgercfo.musicinsights.library.dto.LibraryDtos.CreateLibraryAlbumRequest;
import com.ledgercfo.musicinsights.library.dto.LibraryDtos.UpdateLibraryAlbumRequest;
import com.ledgercfo.musicinsights.search.ITunesClient;
import com.ledgercfo.musicinsights.search.dto.SearchDtos.ITunesResult;
import com.ledgercfo.musicinsights.user.User;
import com.ledgercfo.musicinsights.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LibraryServiceTest {

    private static final Long USER_ID = 1L;
    private static final Long OTHER_USER_ID = 2L;

    @Mock private LibraryAlbumRepository repository;
    @Mock private UserRepository userRepository;
    @Mock private ITunesClient iTunesClient;

    private LibraryService service;

    @BeforeEach
    void setUp() {
        service = new LibraryService(repository, userRepository, new LibraryMapper(), iTunesClient);
        when(userRepository.getReferenceById(anyLong()))
                .thenReturn(new User("u@e.com", "hash", "U"));
        when(repository.save(any(LibraryAlbum.class)))
                .thenAnswer(inv -> inv.getArgument(0));
    }

    private static CreateLibraryAlbumRequest fullRequest() {
        return new CreateLibraryAlbumRequest(1122782080L, "Parachutes", "Coldplay",
                "Alternative", LocalDate.of(2000, 7, 10), 10, new BigDecimal("9.99"),
                "https://art/400x400bb.jpg", (short) 5, "Great record");
    }

    @Test
    @DisplayName("saving a fully-specified album does not call the catalog")
    void createDoesNotLookUpWhenComplete() {
        when(repository.existsByUserIdAndAppleCatalogId(USER_ID, 1122782080L)).thenReturn(false);

        var result = service.create(USER_ID, fullRequest());

        assertThat(result.title()).isEqualTo("Parachutes");
        assertThat(result.userRating()).isEqualTo((short) 5);
        verify(iTunesClient, never()).lookup(anyLong());
    }

    @Test
    @DisplayName("saving with only a catalog id back-fills from the catalog")
    void createEnrichesFromCatalog() {
        when(repository.existsByUserIdAndAppleCatalogId(USER_ID, 1122782080L)).thenReturn(false);
        when(iTunesClient.lookup(1122782080L)).thenReturn(new ITunesResult(
                1122782080L, null, 1L, "Parachutes", null, "Coldplay", "Alternative",
                "2000-07-10T07:00:00Z", 10, null, new BigDecimal("9.99"), null,
                "https://art/100x100bb.jpg", "https://view", null, "USA", "notExplicit"));

        var result = service.create(USER_ID,
                new CreateLibraryAlbumRequest(1122782080L, null, null, null, null, null,
                        null, null, null, null));

        assertThat(result.title()).isEqualTo("Parachutes");
        assertThat(result.artistName()).isEqualTo("Coldplay");
        assertThat(result.genre()).isEqualTo("Alternative");
        assertThat(result.releaseDate()).isEqualTo(LocalDate.of(2000, 7, 10));
        assertThat(result.artworkUrl()).isEqualTo("https://art/400x400bb.jpg");
    }

    @Test
    @DisplayName("saving an unresolvable id is a 400, not a half-populated row")
    void createFailsWhenCatalogCannotResolve() {
        when(repository.existsByUserIdAndAppleCatalogId(USER_ID, 999L)).thenReturn(false);
        when(iTunesClient.lookup(999L)).thenReturn(null);

        assertThatThrownBy(() -> service.create(USER_ID,
                new CreateLibraryAlbumRequest(999L, null, null, null, null, null, null,
                        null, null, null)))
                .isInstanceOf(ApiException.BadRequest.class)
                .hasMessageContaining("Could not resolve album");

        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("saving the same album twice is a 409")
    void createRejectsDuplicate() {
        when(repository.existsByUserIdAndAppleCatalogId(USER_ID, 1122782080L)).thenReturn(true);

        assertThatThrownBy(() -> service.create(USER_ID, fullRequest()))
                .isInstanceOf(ApiException.Conflict.class);

        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("another user's row is reported as 404, not 403")
    void otherUsersRowIsNotFound() {
        when(repository.findByIdAndUserId(10L, OTHER_USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(OTHER_USER_ID, 10L))
                .isInstanceOf(ApiException.NotFound.class);
        assertThatThrownBy(() -> service.delete(OTHER_USER_ID, 10L))
                .isInstanceOf(ApiException.NotFound.class);
        assertThatThrownBy(() -> service.update(OTHER_USER_ID, 10L,
                new UpdateLibraryAlbumRequest((short) 5, "hacked")))
                .isInstanceOf(ApiException.NotFound.class);
    }

    @Test
    @DisplayName("update changes only the user-owned fields")
    void updateTouchesOnlyUserFields() {
        LibraryAlbum existing = new LibraryAlbum(new User("u@e.com", "h", "U"),
                1122782080L, "Parachutes", "Coldplay");
        existing.setGenre("Alternative");
        existing.setTrackCount(10);
        when(repository.findByIdAndUserId(10L, USER_ID)).thenReturn(Optional.of(existing));

        var result = service.update(USER_ID, 10L,
                new UpdateLibraryAlbumRequest((short) 4, "  Revisited  "));

        assertThat(result.userRating()).isEqualTo((short) 4);
        assertThat(result.userNotes()).isEqualTo("Revisited");
        // Catalog fields are untouched.
        assertThat(result.title()).isEqualTo("Parachutes");
        assertThat(result.genre()).isEqualTo("Alternative");
        assertThat(result.trackCount()).isEqualTo(10);
    }

    @Test
    @DisplayName("PUT with an empty body clears the rating and notes")
    void updateClearsFields() {
        LibraryAlbum existing = new LibraryAlbum(new User("u@e.com", "h", "U"),
                1L, "T", "A");
        existing.setUserRating((short) 5);
        existing.setUserNotes("old note");
        when(repository.findByIdAndUserId(10L, USER_ID)).thenReturn(Optional.of(existing));

        var result = service.update(USER_ID, 10L, new UpdateLibraryAlbumRequest(null, null));

        assertThat(result.userRating()).isNull();
        assertThat(result.userNotes()).isNull();
    }
}
