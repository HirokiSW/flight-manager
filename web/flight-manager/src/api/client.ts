import { getToken } from '../auth/token';
import type { ApiError } from './types';

const baseUrl = (import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080').replace(/\/$/, '');
const SLOW_REQUEST_DELAY_MS = 3000;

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

export function getErrorMessage(error: unknown): string {
  if (error instanceof ApiRequestError) {
    return error.message;
  }
  return 'Something went wrong. Please try again.';
}

type UnauthorizedHandler = () => void;
let unauthorizedHandler: UnauthorizedHandler | null = null;

export function setUnauthorizedHandler(handler: UnauthorizedHandler | null): void {
  unauthorizedHandler = handler;
}

type SlowRequestListener = (isSlow: boolean) => void;
const slowRequestListeners = new Set<SlowRequestListener>();
let pendingRequestCount = 0;
let slowRequestTimer: number | null = null;
let slowRequestActive = false;

function notifySlowRequestListeners(): void {
  for (const listener of slowRequestListeners) {
    listener(slowRequestActive);
  }
}

export function subscribeToSlowRequests(listener: SlowRequestListener): () => void {
  slowRequestListeners.add(listener);
  return () => {
    slowRequestListeners.delete(listener);
  };
}

export function isSlowRequestActive(): boolean {
  return slowRequestActive;
}

function startRequest(): void {
  pendingRequestCount += 1;
  if (pendingRequestCount === 1 && !slowRequestActive) {
    slowRequestTimer = window.setTimeout(() => {
      slowRequestTimer = null;
      slowRequestActive = true;
      notifySlowRequestListeners();
    }, SLOW_REQUEST_DELAY_MS);
  }
}

function finishRequest(): void {
  pendingRequestCount -= 1;
  if (pendingRequestCount === 0) {
    if (slowRequestTimer !== null) {
      window.clearTimeout(slowRequestTimer);
      slowRequestTimer = null;
    }
    if (slowRequestActive) {
      slowRequestActive = false;
      notifySlowRequestListeners();
    }
  }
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

  startRequest();
  try {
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
  } finally {
    finishRequest();
  }
}
