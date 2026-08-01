/** Mirrors the backend DTOs. Kept hand-written so drift shows up as a type error. */

export interface AuthUser {
  id: number;
  email: string;
  displayName: string;
}

export interface AuthResponse {
  token: string;
  tokenType: string;
  expiresInSeconds: number;
  user: AuthUser;
}

export interface CatalogItem {
  appleCatalogId: number;
  title: string;
  artistName: string;
  genre: string | null;
  releaseDate: string | null;
  trackCount: number | null;
  durationMillis: number | null;
  price: number | null;
  artworkUrl: string | null;
  viewUrl: string | null;
  savedInLibrary: boolean;
}

export interface SearchResponse {
  query: string;
  type: string;
  count: number;
  limit: number;
  offset: number;
  results: CatalogItem[];
}

export interface LibraryAlbum {
  id: number;
  appleCatalogId: number;
  title: string;
  artistName: string;
  genre: string | null;
  releaseDate: string | null;
  trackCount: number | null;
  collectionPrice: number | null;
  artworkUrl: string | null;
  userRating: number | null;
  userNotes: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface PagedResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  first: boolean;
  last: boolean;
}

export interface LabelledCount {
  label: string;
  count: number;
}

export interface YearCount {
  year: number;
  count: number;
}

export interface HistogramBucket {
  label: string;
  lowerBound: number;
  upperBound: number | null;
  count: number;
}

export interface GrowthPoint {
  month: string;
  added: number;
  cumulative: number;
}

export interface AnalyticsSummary {
  totalAlbums: number;
  distinctArtists: number;
  distinctGenres: number;
  totalTracks: number;
  averageRating: number | null;
  ratedAlbums: number;
  earliestReleaseYear: number | null;
  latestReleaseYear: number | null;
}

export interface AnalyticsResponse {
  summary: AnalyticsSummary;
  albumsByGenre: LabelledCount[];
  topArtists: LabelledCount[];
  releasesByYear: YearCount[];
  trackCountHistogram: HistogramBucket[];
  libraryGrowth: GrowthPoint[];
  ratingDistribution: LabelledCount[];
}

export interface LibraryQueryFilter {
  titleContains?: string | null;
  artistContains?: string | null;
  genres?: string[] | null;
  releasedFromYear?: number | null;
  releasedToYear?: number | null;
  minTrackCount?: number | null;
  maxTrackCount?: number | null;
  minRating?: number | null;
  maxRating?: number | null;
  unratedOnly?: boolean | null;
  notesContains?: string | null;
  sortBy?: string | null;
  sortDirection?: string | null;
  limit?: number | null;
}

export interface NlQueryResponse {
  question: string;
  interpretation: string;
  answer: string;
  filter: LibraryQueryFilter;
  matchCount: number;
  results: LibraryAlbum[];
  plannedBy: string;
  notice: string | null;
}

export interface InsightsResponse {
  summary: string;
  highlights: string[];
  recommendations: string[];
  generatedBy: string;
  notice: string | null;
}

export interface AiStatusResponse {
  enabled: boolean;
  provider: string;
  model: string;
}

/** The single error shape the backend returns for every non-2xx response. */
export interface ApiErrorPayload {
  timestamp: string;
  status: number;
  code: string;
  message: string;
  path: string;
  fieldErrors?: { field: string; message: string }[];
}
