package com.ledgercfo.musicinsights.library;

import com.ledgercfo.musicinsights.auth.AuthenticatedUser;
import com.ledgercfo.musicinsights.common.ApiException;
import com.ledgercfo.musicinsights.library.dto.LibraryDtos.CreateLibraryAlbumRequest;
import com.ledgercfo.musicinsights.library.dto.LibraryDtos.LibraryAlbumResponse;
import com.ledgercfo.musicinsights.library.dto.LibraryDtos.PagedResponse;
import com.ledgercfo.musicinsights.library.dto.LibraryDtos.UpdateLibraryAlbumRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

@RestController
@RequestMapping("/api/library")
@Validated
@Tag(name = "Library")
public class LibraryController {

    private final LibraryService libraryService;

    public LibraryController(LibraryService libraryService) {
        this.libraryService = libraryService;
    }

    @GetMapping
    @Operation(summary = "List the caller's saved albums (paged)")
    public ResponseEntity<PagedResponse<LibraryAlbumResponse>> list(
            @AuthenticationPrincipal AuthenticatedUser user,

            @RequestParam(value = "page", defaultValue = "0")
            @Min(value = 0, message = "must be zero or greater") int page,

            @RequestParam(value = "size", defaultValue = "12")
            @Min(value = 1, message = "must be at least 1")
            @Max(value = 100, message = "must be at most 100") int size,

            @RequestParam(value = "sort", defaultValue = "createdAt") String sort,

            @RequestParam(value = "direction", defaultValue = "desc") String direction) {

        Sort.Direction dir = "asc".equalsIgnoreCase(direction)
                ? Sort.Direction.ASC
                : Sort.Direction.DESC;

        // Whitelist the sort key: it is interpolated into a JPQL order-by, so an
        // unchecked value from the query string must never reach the persistence layer.
        if (!LibraryService.SORTABLE_FIELDS.contains(sort)) {
            throw new ApiException.BadRequest(
                    "Cannot sort by '" + sort + "'. Allowed: " + LibraryService.SORTABLE_FIELDS);
        }

        var result = libraryService.list(user.id(), PageRequest.of(page, size, dir, sort));
        return ResponseEntity.ok(PagedResponse.from(result));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Fetch one saved album")
    public ResponseEntity<LibraryAlbumResponse> get(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long id) {
        return ResponseEntity.ok(libraryService.get(user.id(), id));
    }

    @PostMapping
    @Operation(summary = "Save an album from the catalog into the caller's library")
    public ResponseEntity<LibraryAlbumResponse> create(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody CreateLibraryAlbumRequest request) {

        LibraryAlbumResponse created = libraryService.create(user.id(), request);

        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();

        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update the caller's rating and notes for a saved album")
    public ResponseEntity<LibraryAlbumResponse> update(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long id,
            @Valid @RequestBody UpdateLibraryAlbumRequest request) {
        return ResponseEntity.ok(libraryService.update(user.id(), id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Remove an album from the caller's library")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long id) {
        libraryService.delete(user.id(), id);
        return ResponseEntity.noContent().build();
    }
}
