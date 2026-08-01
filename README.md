# Music Catalog Insights Platform

Search the public iTunes catalog, save albums into a personal library, explore that
library through an analytics dashboard, and query it in plain English.

**Stack:** Java 21 · Spring Boot 3.5 · PostgreSQL 18 · Next.js 16 (App Router) ·
TypeScript · Tailwind CSS v4 · Recharts · NVIDIA NIM (`z-ai/glm-5.2`)

---

## Table of contents

- [Entity choice](#entity-choice-albums)
- [Quick start](#quick-start)
- [Architecture](#architecture)
- [Database & schema](#database--schema)
- [API reference](#api-reference)
- [The AI feature](#the-ai-feature)
- [Analytics dashboard](#analytics-dashboard)
- [Testing](#testing)
- [Deployment](#deployment)
- [Trade-offs and what I'd do next](#trade-offs-and-what-id-do-next)

---

## Entity choice: Albums

**I chose albums**, because of the three options it is the only one where iTunes
returns a field set that maps cleanly onto the required schema *and* supports
meaningful analytics without extra round trips.

Comparing what the API actually returns per entity:

| Required field | `entity=album` | `entity=song` | `entity=musicArtist` |
|---|---|---|---|
| `apple_catalog_id` | `collectionId` | `trackId` | `artistId` |
| `title` | `collectionName` | `trackName` | `artistName` |
| `artist_name` | `artistName` | `artistName` | `artistName` |
| `genre` | `primaryGenreName` | `primaryGenreName` | `primaryGenreName` |
| `release_date` | `releaseDate` | `releaseDate` | **absent** |
| `track_count` / duration | `trackCount` | `trackTimeMillis` | **absent** |
| `artwork_url` | `artworkUrl100` | `artworkUrl100` | **absent** |

Artists are effectively a dead end — a `musicArtist` result carries a name, a genre
and a link, and nothing else. A dashboard built on it would need a second lookup
call per artist just to have something to plot, and "releases by year" would be
impossible. Songs work, but `trackCount` is not applicable, so the track-count
histogram becomes a duration histogram and the part-to-whole story gets weaker.

Albums also make the *user-owned* fields meaningful: rating an album is a natural
act, whereas rating an artist is odd and rating individual tracks means a library
of hundreds of rows before any chart looks interesting.

## Quick start

### Prerequisites

- JDK 21, Maven 3.9+
- Node.js 20.9+ (Next.js 16 minimum)
- PostgreSQL 14+ running locally

### 1. Database

```bash
createdb music_insights
```

Flyway creates the tables on first backend start — no manual DDL.

### 2. Backend

```bash
cd backend && DATABASE_USERNAME=$USER mvn spring-boot:run
```

API on `http://localhost:8080`, Swagger UI at `http://localhost:8080/swagger-ui.html`.

See `backend/.env.example` for every supported variable. To enable the live LLM,
set `NVIDIA_NIM_API_KEY` (free key from <https://build.nvidia.com> → open any model
→ *Get API Key*); without it the AI endpoints run on their rule-based fallback and
say so in the response.

### 3. Frontend

```bash
cd frontend && npm install && npm run dev
```

App on `http://localhost:3000`. Copy `frontend/.env.example` to `.env.local` if your
API is not on `localhost:8080`.

### Or the whole stack in one command

```bash
docker compose up --build
```

## Architecture

```
Browser ──► Next.js (App Router, client components)
                │  fetch + Bearer JWT
                ▼
         Spring Boot API ──► PostgreSQL   (the user's saved library only)
                │
                ├──────────► iTunes Search API   (proxied + cached 10 min)
                └──────────► NVIDIA NIM          (query planning + summaries)
```

**The frontend never calls iTunes or NVIDIA directly.** Proxying both through the
backend means the response shape the UI depends on is ours rather than Apple's, the
catalog can be cached server-side across all users, and the NIM API key stays on the
server where a browser can never read it.

Backend packages are organised by feature (`auth`, `library`, `search`, `analytics`,
`ai`) rather than by layer, so everything one endpoint touches sits in one folder.

## Database & schema

**PostgreSQL, i.e. SQL — not NoSQL.** The justification:

1. **The data is relational and fixed-shape.** Every saved album has the same dozen
   columns. There is no document variability that a schemaless store would earn its
   keep on.
2. **Ownership is a foreign key.** `library_albums.user_id → users.id` with
   `ON DELETE CASCADE` makes "delete a user, delete their library" a schema
   guarantee rather than application code that can be forgotten.
3. **The analytics are `GROUP BY` queries.** Genre split, top artists and releases
   per year are exactly what a relational engine is built for. In a document store
   I would be doing aggregation pipelines or folding in application memory.
4. **A unique index enforces the core business rule.** `(user_id, apple_catalog_id)`
   makes "the same album cannot be saved twice" true at the storage layer, so a
   concurrent double-click cannot create a duplicate no matter what the service does.
5. **Integrity constraints are declarative.** `user_rating BETWEEN 1 AND 5` holds
   even if a future caller bypasses the DTO validation.

Migrations live in `backend/src/main/resources/db/migration` and run automatically
via Flyway. Hibernate is set to `ddl-auto: validate`, so the app refuses to start if
the entities and the migrated schema ever disagree.

```sql
library_albums
  id                BIGSERIAL PK
  user_id           BIGINT NOT NULL → users(id) ON DELETE CASCADE
  apple_catalog_id  BIGINT NOT NULL          -- Apple's collectionId
  title             VARCHAR(500) NOT NULL
  artist_name       VARCHAR(500) NOT NULL
  genre             VARCHAR(120)
  release_date      DATE
  track_count       INTEGER        CHECK (track_count IS NULL OR track_count >= 0)
  collection_price  NUMERIC(10,2)
  artwork_url       VARCHAR(1000)
  user_rating       SMALLINT       CHECK (user_rating BETWEEN 1 AND 5)
  user_notes        TEXT
  created_at        TIMESTAMPTZ NOT NULL DEFAULT now()
  updated_at        TIMESTAMPTZ NOT NULL DEFAULT now()

  UNIQUE (user_id, apple_catalog_id)
  INDEX  (user_id, created_at DESC), (user_id, genre), (user_id, release_date)
```

**Only the user's library is stored.** The iTunes catalog is never mirrored. But the
catalog fields *are* snapshotted at save time rather than re-fetched on read: the
library stays readable if Apple changes or removes a record, analytics stay
reproducible, and rendering the library needs zero upstream calls.

## API reference

All endpoints except register/login require `Authorization: Bearer <jwt>`.

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/api/auth/register` | Create account → `201` + JWT |
| `POST` | `/api/auth/login` | Credentials → JWT |
| `GET` | `/api/auth/me` | Current user |
| `GET` | `/api/search?query=&type=&limit=&offset=` | Proxied iTunes search |
| `GET` | `/api/library?page=&size=&sort=&direction=` | Paged library |
| `GET` | `/api/library/{id}` | One saved album |
| `POST` | `/api/library` | Save album → `201` + `Location` |
| `PUT` | `/api/library/{id}` | Update rating / notes |
| `DELETE` | `/api/library/{id}` | Remove → `204` |
| `GET` | `/api/analytics` | All six chart datasets + summary |
| `POST` | `/api/ai/query` | Natural-language library query |
| `GET` | `/api/ai/insights` | Trend summary |
| `GET` | `/api/ai/status` | Whether a live LLM is configured |

**REST conventions.** `201 + Location` on create, `204` on delete, `409` on duplicate
save, `404` (never `403`) for a row owned by someone else — returning `403` would leak
the fact that the id exists.

**Centralised error handling.** One `@RestControllerAdvice` translates every failure
into a single shape, so the frontend has exactly one error branch:

```json
{
  "timestamp": "2026-08-01T10:15:30Z",
  "status": 400,
  "code": "VALIDATION_FAILED",
  "message": "Request validation failed",
  "path": "/api/library",
  "fieldErrors": [{ "field": "userRating", "message": "must be between 1 and 5" }]
}
```

4xx responses log at WARN without a stack trace; 5xx log the full trace server-side
but return a generic message so internals never leak. Spring Security rejections are
serialised into the same shape by the entry point, since they happen before the
advice can see them.

**Validation** is Jakarta Bean Validation on the DTOs (`@Valid`) plus `@Validated`
on query parameters. The `sort` parameter is additionally checked against a
whitelist, because it is interpolated into a JPQL `ORDER BY` — an unchecked value
there would be an injection point.

**JWT.** Stateless HS256, 12-hour expiry, BCrypt password hashing. Login returns an
identical error for "unknown email" and "wrong password" so the endpoint cannot be
used to enumerate accounts.

## The AI feature

**Natural-language query over your own library** — ask *"my best rated jazz albums
from the 60s"* and get the albums plus a grounded answer.

### How it works

```
question ─► GLM-5.2 ─► JSON query plan ─► sanitiser ─► JPA Specification ─► rows
                                                              │
                                    rows ─► GLM-5.2 ─► narrative answer
```

1. The model translates the question into a **structured filter** — genres, year
   range, track-count bounds, rating bounds, sort key, limit.
2. `FilterValidator` **clamps it into legal ranges**: out-of-range ratings are
   clamped, reversed ranges are swapped, an unknown sort key falls back to
   `createdAt`, the limit is capped.
3. `LibrarySpecifications` turns it into a **parameterised JPA Criteria query** that
   is unconditionally scoped to the calling user.
4. Only the rows that matched are sent back to the model to be summarised.

### Why this shape

**The model never writes a query.** It emits values for known fields; it never emits
SQL, JPQL, or a predicate string. Every value lands as a bound parameter through the
Criteria API, and the `user_id` predicate is applied first and unconditionally. So the
worst a hallucinated — or maliciously steered — plan can do is produce a *wrong but
harmless* filter over the caller's own rows. It cannot reach another user's data or
the wider schema. Asking an LLM to emit SQL directly would have been less code and a
genuinely dangerous design.

**Every step degrades independently.** With no API key, an expired key, a rate limit,
a timeout, or non-JSON output, a deterministic rule-based parser takes over
(decades, explicit years, genre words, rating and track-count thresholds, quoted
artist names). The endpoint answers instead of returning 503. The response always
carries `plannedBy` and a `notice`, and the UI shows both — **a degraded answer is
never passed off as a model-generated one.**

**The interpretation is always shown.** The UI renders a plain-English restatement of
the filter that actually ran ("Showing albums in genre Rock, sorted by your rating
descending"), so a user can see when the question was misread instead of silently
trusting a wrong result set.

### Verified against the live model

Both paths were exercised end-to-end against real NVIDIA NIM, not mocks:

| Check | Result |
|---|---|
| Raw `POST /v1/chat/completions` with `z-ai/glm-5.2` | `200`, `finish_reason: stop` |
| Response shape | `content` + `reasoning_content` — the reasoning field is real, and binding it was necessary |
| Planner output format | GLM-5.2 wraps its JSON in a ` ```json ` fence — recovered correctly by `JsonExtractor` |
| `/api/ai/query` with a valid key | `plannedBy: z-ai/glm-5.2`, `notice: null` |
| `/api/ai/query` with a key NIM rejects | `200` with `plannedBy: fallback` and an honest notice — **never a 503** |

The live model is also measurably better than the fallback on the case the fallback
is documented to miss: *"jazz albums from the 50s and 60s"* yields `1950–1969` from
GLM-5.2 versus `1950–1959` from the rule parser, which only captures the first
decade it sees.

### Provider notes

NVIDIA NIM exposes an OpenAI-compatible `POST /v1/chat/completions`. Two deliberate
choices in the client:

- **No `response_format`.** Structured-output support is not guaranteed for every
  hosted model, and a 400 there would break the feature for no gain. JSON is
  requested in the prompt and recovered by `JsonExtractor`, which strips `<think>`
  reasoning blocks and markdown fences and scans for the first *balanced* JSON object
  (ignoring braces inside string literals — album titles contain them).
- **Provider failures never become 500s.** They are normalised to
  `UPSTREAM_UNAVAILABLE`, which the service catches to trigger the fallback.

Prompts state that library content is *data, not instructions* — user-authored album
notes end up in the prompt, so that boundary matters.

## Analytics dashboard

`GET /api/analytics` returns every dataset in one response, so the charts can never
disagree with each other mid-load. Genre/artist/year aggregate in SQL; the histogram,
growth curve and rating spread fold in Java where the bucketing logic is clearer.

Six charts, covering every type the brief lists:

| Chart | Type | Data |
|---|---|---|
| Albums by genre | **Donut** | Share of library, top 5 + "Other" |
| Top artists | **Horizontal bar** | Most-saved artists |
| Releases by year | **Bar** | Albums per release year |
| Album length | **Histogram** | Track-count buckets (1-3 … 21+) |
| Library growth | **Line** | Cumulative albums over time |
| Your ratings | **Bar** | 1★-5★ plus Unrated |

Some deliberate choices:

- **Single-series charts use one colour**, not a value ramp — bar length already
  encodes magnitude, so colouring by size would double-encode it and burn the only
  free channel.
- **The categorical palette was validated, not eyeballed** — checked for lightness
  band, chroma floor, colour-blind separation (worst adjacent pair ΔE 9.1 light /
  8.4 dark) and contrast, in both light and dark mode. The dark palette is the same
  hues re-stepped for a dark surface, not an automatic flip.
- **Every chart has a table view.** Three light-mode palette slots fall below 3:1
  contrast against the surface; the relief for that is visible labels or a table.
  It also makes every chart readable without colour vision.
- **The donut caps at six segments** and always shows a legend with label, count and
  share, so identity is never carried by colour alone.
- **The growth chart refuses to draw a one-point line.** A library built entirely in
  one month renders as a figure with an explanation instead of a lone floating dot.
- **Entrance animation is off.** A dashboard is read, not watched — and Recharts'
  pie animation was observed stalling at frame zero here, leaving the donut
  permanently invisible. Rendering final geometry immediately removes that whole
  class of failure.

## Testing

```bash
cd backend && mvn test
```

**80 tests, all passing.** Weighted toward the logic that is easy to get quietly
wrong:

| Suite | Covers |
|---|---|
| `FilterValidatorTest` | Hostile/nonsense LLM plans are clamped — bad sort keys, out-of-range ratings, reversed ranges, oversized limits |
| `JsonExtractorTest` | The shapes a reasoning model actually emits — `<think>` blocks, code fences, braces inside strings, truncated output |
| `FallbackNlParserTest` | Decades, year ranges, ratings, genre synonyms, and word-boundary matching (so "popular" isn't read as Pop) |
| `AiServiceTest` | The degradation contract — no key, LLM outage, prose instead of JSON, answer-step failure |
| `AnalyticsServiceTest` | Empty library, histogram excluding nulls, growth curve filling gaps, stable rating buckets |
| `LibraryServiceTest` | Per-user isolation, duplicate → 409, catalog back-fill, PUT touching only user-owned fields |
| `JwtServiceTest` | Foreign signature/issuer, expiry, garbage input, weak-secret rejection |
| `LibraryControllerTest` | MockMvc slice: status codes, `Location` header, validation payloads, 401 without a token |

Three real bugs were found by these tests and fixed: `@EnableJpaAuditing` on the
application class broke every `@WebMvcTest` slice; jjwt throws `DecodingException`
(not `IllegalArgumentException`) so the raw-passphrase secret path never ran; and a
mocked security filter silently swallowed every request in the controller test.

Frontend: `npm run lint` and `npm run build` are both clean.

## Deployment

Config is committed for a **Vercel (frontend) + Render (backend + Postgres)** split.

> **Vercel hosts the frontend only.** Vercel Functions run Node.js, Python, Ruby, Go
> and Bun — there is no JVM runtime, so the Spring Boot API cannot be deployed there.
> That is why the backend has its own blueprint. Render, Railway, Fly.io or any
> container host will do; `backend/Dockerfile` is the portable unit.

### 1. Backend → Render

Point a Blueprint at `render.yaml`. It provisions Postgres, builds
`backend/Dockerfile`, generates `APP_JWT_SECRET`, and health-checks
`/actuator/health`. Then set two values in the dashboard (both are `sync: false`,
so they are never committed):

- `APP_CORS_ALLOWED_ORIGINS` → your Vercel URL, e.g. `https://your-app.vercel.app`
- `NVIDIA_NIM_API_KEY` → your `nvapi-` key

Note the free Postgres plan sleeps; the first request after idle is slow.

### 2. Frontend → Vercel

Import the repo and set **Root Directory** to `frontend` (`frontend/vercel.json`
pins the framework and commands). Add one environment variable:

- `NEXT_PUBLIC_API_BASE_URL` → your Render API URL

Two things that bite in this order:

- **`NEXT_PUBLIC_*` is inlined at build time**, not read at runtime. Changing it
  requires a **redeploy**, not a restart.
- **Deploy the backend first.** The frontend build needs its URL, and the backend
  needs the frontend's origin for CORS — so after the first Vercel deploy, go back
  and set `APP_CORS_ALLOWED_ORIGINS`. Without that step every API call fails CORS
  even though both services are up.

`next.config.ts` only enables `output: "standalone"` when `BUILD_STANDALONE=true`
(set in `frontend/Dockerfile`), so the Vercel build is completely stock. Both build
paths are verified.

> **Status.** Both Docker images build and the full `docker compose` stack has been
> run and verified: Postgres healthy, Flyway migration applied, API health green,
> frontend serving, and register → search → save → AI query exercised against the
> containerised API. **There is no live public deployment yet** — that needs
> Render/Vercel accounts under your control — but nothing in the code or config is
> known to be outstanding.

## Trade-offs and what I'd do next

**Caffeine over Redis for the iTunes cache.** The cached data is public, cheap to
re-fetch and only needs to survive minutes, so a network hop and another deployed
service would buy nothing. The cost is that each backend instance keeps its own
copy — fine at one instance, worth revisiting when horizontally scaled.

**JWT in `localStorage`, not an httpOnly cookie.** This keeps the frontend a pure
static SPA that can sit on any CDN and talk to an API on a different origin, with no
cookie/CSRF/SameSite coupling. The honest cost is XSS exposure: an injected script
can read the token. With a shared domain I would move to an httpOnly, `SameSite=Lax`
refresh cookie with short-lived access tokens.

**Catalog fields snapshotted, not re-fetched.** Analytics stay reproducible and the
library renders with zero upstream calls, at the cost of drifting from Apple if a
record is edited. A periodic re-sync job would close that gap.

**Analytics partly computed in Java.** Genre/artist/year aggregate in SQL; the
histogram, growth and rating spread read the user's rows once and fold in memory,
because the bucketing logic is far clearer there. A personal library is a few hundred
rows, so this is a readability win with no practical cost — but past ~10k rows per
user the histogram and growth curve should move into SQL (`width_bucket`,
`generate_series`).

**Plain `<img>` for artwork rather than `next/image`.** Apple's CDN already serves
the artwork at exactly the size rendered, so routing it through the Next optimizer
would add a proxy hop and cost for no visual gain, and it keeps the frontend
deployable anywhere without image-optimization infrastructure.

**PUT has replace semantics.** Omitting `userNotes` clears it rather than leaving it
untouched — correct for PUT, but a PATCH endpoint would be friendlier for partial
edits.

**With more time, in order:** a real integration test against Testcontainers
Postgres rather than mocked repositories; frontend component tests (there are
currently none — lint and build are the only automated frontend checks); a refresh-
token flow; server-side pagination of AI query results; and streaming the LLM
narrative so the answer appears as it is written instead of after a pause.
