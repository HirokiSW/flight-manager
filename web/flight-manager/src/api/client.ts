import { getToken } from '../auth/token';
import type { ApiError } from './types';

const baseUrl = (import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080').replace(/\/$/, '');

export class ApiRequestError extends Error {
  status: number;
  code: string;
  details: string[] | null;

  constructor(status: number, code: string, message: string, details: string[] | null) {
    super(message);
    this.name = 'ApiRequestError';
    this.status = status;
    this.code = code;
    this.details = details;
  }
}

type UnauthorizedHandler = () => void;
let unauthorizedHandler: UnauthorizedHandler | null = null;

export function setUnauthorizedHandler(handler: UnauthorizedHandler | null): void {
  unauthorizedHandler = handler;
}

interface RequestOptions {
  method?: string;
  body?: unknown;
  auth?: boolean;
}

export async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const method = options.method ?? 'GET';
  const useAuth = options.auth !== false;
  const token = useAuth ? getToken() : null;
  const headers: Record<string, string> = {};

  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }
  if (options.body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }

  const response = await fetch(`${baseUrl}${path}`, {
    method,
    headers,
    body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
  });

  if (response.status === 204) {
    return undefined as T;
  }

  if (!response.ok) {
    let errorBody: ApiError | null = null;
    try {
      errorBody = (await response.json()) as ApiError;
    } catch {
      // The response body is not JSON, so keep the fallback values below.
    }

    if (response.status === 401 && token) {
      unauthorizedHandler?.();
    }

    throw new ApiRequestError(
      response.status,
      errorBody?.error ?? `HTTP_${response.status}`,
      errorBody?.message ?? 'Request failed',
      errorBody?.details ?? null,
    );
  }

  return (await response.json()) as T;
}
