package com.ledgercfo.musicinsights.auth;

import java.security.Principal;

/**
 * The authenticated caller, resolved from the JWT on every request.
 *
 * <p>Controllers receive this via {@code @AuthenticationPrincipal} and pass
 * {@link #id()} down to the services, which scope every query by it. That is what
 * guarantees one user can never read or mutate another user's library rows.
 */
public record AuthenticatedUser(Long id, String email, String displayName) implements Principal {

    @Override
    public String getName() {
        return email;
    }
}
