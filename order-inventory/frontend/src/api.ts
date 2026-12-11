import { API_URL } from './config';
import type { Problem } from './types';

export class ApiError extends Error {
  constructor(public status: number, public problem: Problem) {
    super(problem.detail || `HTTP ${status}`);
  }
  get code() { return this.problem.code; }
}

export interface ApiResult<T> { status: number; data: T; headers: Headers; ms: number }

export interface RequestOptions {
  method?: string;
  body?: unknown;
  token?: string | null;
  headers?: Record<string, string>;
}

/** Low-level request: never throws on HTTP errors, returns status + parsed body. Used by the race demo. */
export async function rawRequest<T = unknown>(path: string, opts: RequestOptions = {}): Promise<ApiResult<T>> {
  const headers: Record<string, string> = { Accept: 'application/json', ...opts.headers };
  if (opts.body !== undefined) headers['Content-Type'] = 'application/json';
  if (opts.token) headers.Authorization = `Bearer ${opts.token}`;
  const started = performance.now();
  const res = await fetch(`${API_URL}${path}`, {
    method: opts.method ?? 'GET',
    headers,
    body: opts.body !== undefined ? JSON.stringify(opts.body) : undefined,
    credentials: 'include', // refresh-token cookie
  });
  const text = await res.text();
  const data = text ? JSON.parse(text) : null;
  return { status: res.status, data: data as T, headers: res.headers, ms: Math.round(performance.now() - started) };
}

/** Throwing variant: resolves with the body for 2xx, rejects with ApiError (problem+json) otherwise. */
export async function request<T = unknown>(path: string, opts: RequestOptions = {}): Promise<T> {
  const r = await rawRequest<T>(path, opts);
  if (r.status >= 400) throw new ApiError(r.status, (r.data as unknown as Problem) ?? { status: r.status });
  return r.data;
}

export function newIdempotencyKey(prefix = 'chk'): string {
  const uuid = typeof crypto !== 'undefined' && 'randomUUID' in crypto
    ? crypto.randomUUID()
    : `${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 12)}`;
  return `${prefix}-${uuid}`;
}

export function money(v: number): string {
  return new Intl.NumberFormat('en-US', { style: 'currency', currency: 'USD' }).format(v);
}

export function errorMessage(e: unknown): string {
  if (e instanceof ApiError) {
    const fields = e.problem.errors?.map((f) => `${f.field}: ${f.message}`).join('; ');
    return `${e.status} ${e.code ?? ''} – ${e.message}${fields ? ` (${fields})` : ''}`;
  }
  return e instanceof Error ? e.message : String(e);
}
