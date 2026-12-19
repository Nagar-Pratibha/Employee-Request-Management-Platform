// Thin fetch wrapper for the Spring Boot API.
// - Same-origin requests (proxied by Next.js), session cookie sent automatically.
// - CSRF: the backend sets a readable XSRF-TOKEN cookie; we echo it in X-XSRF-TOKEN on
//   every state-changing request.
// - Errors are RFC 7807 problem documents, surfaced as ApiError.

export const BACKEND_UNREACHABLE =
  "Cannot reach the API server. Make sure the backend is running (cd backend && mvnw spring-boot:test-run) and try again.";

export class ApiError extends Error {
  constructor(
    public readonly status: number,
    message: string,
    public readonly fieldErrors: Record<string, string> = {},
    /** True when the backend could not be reached at all (proxy error, network failure). */
    public readonly unreachable = false,
  ) {
    super(message);
  }
}

function readCookie(name: string): string | null {
  if (typeof document === "undefined") return null;
  const match = document.cookie.split("; ").find((c) => c.startsWith(`${name}=`));
  return match ? decodeURIComponent(match.substring(name.length + 1)) : null;
}

async function ensureCsrfToken(): Promise<string | null> {
  let token = readCookie("XSRF-TOKEN");
  if (!token) {
    try {
      await fetch("/api/auth/csrf", { credentials: "same-origin" });
    } catch {
      // Network failure is reported by the actual request that follows.
    }
    token = readCookie("XSRF-TOKEN");
  }
  return token;
}

type Query = Record<string, string | number | boolean | null | undefined>;

function withQuery(path: string, query?: Query): string {
  if (!query) return path;
  const params = new URLSearchParams();
  for (const [k, v] of Object.entries(query)) {
    if (v !== undefined && v !== null && v !== "") params.set(k, String(v));
  }
  const qs = params.toString();
  return qs ? `${path}?${qs}` : path;
}

async function request<T>(method: string, path: string, body?: unknown, query?: Query): Promise<T> {
  const headers: Record<string, string> = { Accept: "application/json" };
  if (body !== undefined) headers["Content-Type"] = "application/json";
  if (method !== "GET") {
    const token = await ensureCsrfToken();
    if (token) headers["X-XSRF-TOKEN"] = token;
  }

  let res: Response;
  try {
    res = await fetch(withQuery(path, query), {
      method,
      headers,
      credentials: "same-origin",
      body: body === undefined ? undefined : JSON.stringify(body),
      cache: "no-store",
    });
  } catch {
    throw new ApiError(0, BACKEND_UNREACHABLE, {}, true);
  }

  if (res.status === 204) return undefined as T;
  const text = await res.text();
  const data = text ? safeJson(text) : null;

  if (!res.ok) {
    // The backend always answers with JSON. A 5xx with a non-JSON body comes from the Next.js
    // proxy itself, which means the API server is down or unreachable.
    if (res.status >= 500 && data === null) {
      throw new ApiError(res.status, BACKEND_UNREACHABLE, {}, true);
    }
    const problem = (data && typeof data === "object" ? data : {}) as {
      detail?: unknown;
      errors?: Record<string, string>;
    };
    const detail = problem.detail ? String(problem.detail) : defaultMessage(res.status);
    const errors = problem.errors ?? {};
    throw new ApiError(res.status, detail, errors);
  }
  return data as T;
}

function safeJson(text: string): unknown {
  try {
    return JSON.parse(text);
  } catch {
    return null;
  }
}

function defaultMessage(status: number): string {
  switch (status) {
    case 401:
      return "Your session has expired. Please sign in again.";
    case 403:
      return "You are not authorized to perform this action.";
    case 404:
      return "The requested item was not found.";
    case 409:
      return "This item was changed by someone else. Please reload.";
    default:
      return "Something went wrong. Please try again.";
  }
}

export const api = {
  get: <T>(path: string, query?: Query) => request<T>("GET", path, undefined, query),
  post: <T>(path: string, body?: unknown) => request<T>("POST", path, body ?? {}),
  put: <T>(path: string, body: unknown) => request<T>("PUT", path, body),
  patch: <T>(path: string, body?: unknown) => request<T>("PATCH", path, body),
};

export function errorMessage(err: unknown): string {
  if (err instanceof ApiError) return err.message;
  return BACKEND_UNREACHABLE;
}
