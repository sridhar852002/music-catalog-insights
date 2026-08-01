-- Music Catalog Insights Platform - initial schema
--
-- Design notes:
--   * We persist ONLY the user's saved library. The iTunes catalog itself is never
--     mirrored; search results are proxied live (and cached in-memory for 10 min).
--   * `library_albums` is denormalised on purpose: title / artist_name / genre are
--     snapshotted at save time so the library stays readable and analytics stay
--     reproducible even if the upstream Apple catalog record changes or disappears.

CREATE TABLE users (
    id            BIGSERIAL    PRIMARY KEY,
    email         VARCHAR(254) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    display_name  VARCHAR(80)  NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Emails are stored lower-cased by the application; a plain unique index is
-- therefore sufficient and stays index-usable for login lookups.
CREATE UNIQUE INDEX ux_users_email ON users (email);

CREATE TABLE library_albums (
    id               BIGSERIAL     PRIMARY KEY,
    user_id          BIGINT        NOT NULL REFERENCES users (id) ON DELETE CASCADE,

    -- Apple's collectionId for the album. Kept so we can de-duplicate saves and
    -- re-hydrate from /lookup?id=... later without another text search.
    apple_catalog_id BIGINT        NOT NULL,

    title            VARCHAR(500)  NOT NULL,
    artist_name      VARCHAR(500)  NOT NULL,
    genre            VARCHAR(120),
    release_date     DATE,
    track_count      INTEGER,
    collection_price NUMERIC(10,2),
    artwork_url      VARCHAR(1000),

    -- User-owned enrichment: the two fields that make this "their" library
    -- rather than a copy of Apple's.
    user_rating      SMALLINT      CHECK (user_rating BETWEEN 1 AND 5),
    user_notes       TEXT,

    created_at       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ   NOT NULL DEFAULT now(),

    CONSTRAINT ck_library_albums_track_count CHECK (track_count IS NULL OR track_count >= 0)
);

-- One save per album per user: makes POST /api/library idempotent-ish and lets the
-- service return 409 instead of silently creating duplicates.
CREATE UNIQUE INDEX ux_library_albums_user_catalog
    ON library_albums (user_id, apple_catalog_id);

-- Every read path is scoped by user_id, usually ordered by created_at (library list)
-- or grouped by genre / release_date (analytics).
CREATE INDEX ix_library_albums_user_created ON library_albums (user_id, created_at DESC);
CREATE INDEX ix_library_albums_user_genre   ON library_albums (user_id, genre);
CREATE INDEX ix_library_albums_user_release ON library_albums (user_id, release_date);
