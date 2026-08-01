import { authStore } from "./auth-store";
import type {
  AnalyticsResponse,
  AiStatusResponse,
  ApiErrorPayload,
  AuthResponse,
  InsightsResponse,
  LibraryAlbum,
  NlQueryResponse,
  PagedResponse,
  SearchResponse,
} from "./types";

const BASE_URL = process.env.NEXT_PUBLIC_API_BASE_URL ?? "http://localhost:8080";

/**
 * Error thrown for any non-2xx response, carrying the backend's structured payload so
 * callers can render field-level messages rather than a generic string.
 */
export class ApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly fieldErrors: { field: string; message: string }[];

  constructor(status: number, payload: Partial<ApiErrorPayload> | null, fallback: string) {
    super(payload?.message || fallback);
    this.name = "ApiError";
    this.status = status;
    this.code = payload?.code ?? "UNKNOWN";
    this.fieldErrors = payload?.fieldErrors ?? [];
  }

  /** Field errors flattened into one readable line, for compact form feedback. */
  get detail(): string {
    if (this.fieldErrors.length === 0) return this.message;
    return this.fieldErrors.map((f) => `${f.field}: ${f.message}`).join(" · ");
  }
}

interface RequestOptions {
  method?: string;
  body?: unknown;
  signal?: AbortSignal;
  /** Auth endpoints must not send a stale token. */
  skipAuth?: boolean;
}

async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { method = "GET", body, signal, skipAuth } = options;

  const headers: Record<string, string> = {};
  if (body !== undefined) headers["Content-Type"] = "application/json";

  if (!skipAuth) {
    const token = authStore.getToken();
    if (token) headers.Authorization = `Bearer ${token}`;
  }

  let response: Response;
  try {
    response = await fetch(`${BASE_URL}${path}`, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
      signal,
    });
  } catch (error) {
    // AbortError is the caller cancelling (debounced search); let it through untouched.
    if (error instanceof DOMException && error.name === "AbortError") throw error;
    throw new ApiError(0, null, "Could not reach the server. Is the backend running?");
  }

  if (response.status === 204) return undefined as T;

  const text = await response.text();
  const payload = text ? safeJsonParse(text) : null;

  if (!response.ok) {
    /*
     * A 401 means the token is missing, expired or invalid. Clearing it here (rather
     * than in every caller) means the next render sees a logged-out state instead of
     * looping on requests that can never succeed.
     */
    if (response.status === 401 && typeof window !== "undefined" && !skipAuth) {
      authStore.clear();
    }
    throw new ApiError(
      response.status,
      payload as ApiErrorPayload | null,
      `Request failed with status ${response.status}`,
    );
  }

  return payload as T;
}

function safeJsonParse(text: string): unknown {
  try {
    return JSON.parse(text);
  } catch {
    return null;
  }
}

export const api = {
  register(email: string, password: string, displayName: string) {
    return request<AuthResponse>("/api/auth/register", {
      method: "POST",
      body: { email, password, displayName },
      skipAuth: true,
    });
  },

  login(email: string, password: string) {
    return request<AuthResponse>("/api/auth/login", {
      method: "POST",
      body: { email, password },
      skipAuth: true,
    });
  },

  search(query: string, type: string, limit: number, offset: number, signal?: AbortSignal) {
    const params = new URLSearchParams({
      query,
      type,
      limit: String(limit),
      offset: String(offset),
    });
    return request<SearchResponse>(`/api/search?${params}`, { signal });
  },

  getLibrary(page: number, size: number, sort: string, direction: string) {
    const params = new URLSearchParams({
      page: String(page),
      size: String(size),
      sort,
      direction,
    });
    return request<PagedResponse<LibraryAlbum>>(`/api/library?${params}`);
  },

  saveAlbum(body: Record<string, unknown>) {
    return request<LibraryAlbum>("/api/library", { method: "POST", body });
  },

  updateAlbum(id: number, userRating: number | null, userNotes: string | null) {
    return request<LibraryAlbum>(`/api/library/${id}`, {
      method: "PUT",
      body: { userRating, userNotes },
    });
  },

  deleteAlbum(id: number) {
    return request<void>(`/api/library/${id}`, { method: "DELETE" });
  },

  getAnalytics() {
    return request<AnalyticsResponse>("/api/analytics");
  },

  askAi(question: string) {
    return request<NlQueryResponse>("/api/ai/query", {
      method: "POST",
      body: { question },
    });
  },

  getInsights() {
    return request<InsightsResponse>("/api/ai/insights");
  },

  getAiStatus() {
    return request<AiStatusResponse>("/api/ai/status");
  },
};
