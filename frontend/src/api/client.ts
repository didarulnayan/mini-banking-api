/*
 * The one place that talks HTTP. Every API call goes through request(), which:
 *  - prefixes /api/v1 and sends JSON,
 *  - attaches the JWT as "Authorization: Bearer ...",
 *  - turns the backend's error body (RFC 7807 ProblemDetail) into an ApiError,
 *  - tells the auth layer when the server answers 401 (expired or invalid token).
 */

const BASE_URL = '/api/v1';

/** The backend's error body: { status, title, detail, code, timestamp, errors?, ...details } */
interface ProblemBody {
  status?: number;
  title?: string;
  detail?: string;
  code?: string;
  errors?: Record<string, string>;
  [extra: string]: unknown;
}

export class ApiError extends Error {
  readonly status: number;
  /** Machine-readable code such as INSUFFICIENT_FUNDS, or NETWORK_ERROR when the server was unreachable. */
  readonly code: string;
  /** Per-field validation messages, keyed by request field name. */
  readonly fieldErrors: Record<string, string>;
  /** Extra values the backend attached, e.g. remainingToday for DAILY_LIMIT_EXCEEDED. */
  readonly details: Record<string, unknown>;

  constructor(status: number, code: string, message: string, fieldErrors = {}, details = {}) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
    this.fieldErrors = fieldErrors;
    this.details = details;
  }
}

let accessToken: string | null = null;
let onUnauthorized: (() => void) | null = null;

export function setAccessToken(token: string | null) {
  accessToken = token;
}

/** Called by the auth layer so a 401 anywhere signs the user out. */
export function setUnauthorizedHandler(handler: (() => void) | null) {
  onUnauthorized = handler;
}

type QueryValue = string | number | boolean | null | undefined;

export interface RequestOptions {
  method?: 'GET' | 'POST';
  body?: unknown;
  query?: Record<string, QueryValue>;
  headers?: Record<string, string>;
  signal?: AbortSignal;
}

export function buildUrl(path: string, query?: Record<string, QueryValue>): string {
  const params = new URLSearchParams();
  for (const [key, value] of Object.entries(query ?? {})) {
    if (value !== undefined && value !== null && value !== '') params.set(key, String(value));
  }
  const qs = params.toString();
  return `${BASE_URL}${path}${qs ? `?${qs}` : ''}`;
}

/** Sends a request and returns the parsed JSON body together with the response headers. */
export async function requestWithHeaders<T>(
  path: string,
  options: RequestOptions = {},
): Promise<{ data: T; headers: Headers }> {
  const headers: Record<string, string> = { Accept: 'application/json', ...options.headers };
  if (options.body !== undefined) headers['Content-Type'] = 'application/json';
  if (accessToken) headers.Authorization = `Bearer ${accessToken}`;

  let response: Response;
  try {
    response = await fetch(buildUrl(path, options.query), {
      method: options.method ?? 'GET',
      headers,
      body: options.body === undefined ? undefined : JSON.stringify(options.body),
      signal: options.signal,
    });
  } catch (error) {
    if (error instanceof DOMException && error.name === 'AbortError') throw error;
    throw new ApiError(0, 'NETWORK_ERROR', 'We could not reach the bank. Check your connection and try again.');
  }

  const text = await response.text();
  const body: unknown = text ? safeJson(text) : null;

  if (!response.ok) {
    const problem = (body ?? {}) as ProblemBody;
    const { status, title, detail, code, errors, timestamp, type, instance, ...details } = problem;
    void status; void title; void timestamp; void type; void instance;
    if (response.status === 401 && accessToken) onUnauthorized?.();
    throw new ApiError(
      response.status,
      code ?? `HTTP_${response.status}`,
      detail ?? 'Something went wrong. Please try again.',
      errors ?? {},
      details,
    );
  }
  return { data: body as T, headers: response.headers };
}

export async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  return (await requestWithHeaders<T>(path, options)).data;
}

function safeJson(text: string): unknown {
  try {
    return JSON.parse(text);
  } catch {
    return null;
  }
}
