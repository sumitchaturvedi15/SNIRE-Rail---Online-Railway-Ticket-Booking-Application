import { HttpErrorResponse } from '@angular/common/http';
import { ApiErrorResponse } from '../../models/error.model';

export interface ParsedHttpError {
  status: number;
  message: string;
  fieldErrors?: Record<string, string>;
}

/**
 * Extracts a clean user-facing message and optional field validation errors
 * from Spring Boot gateway/microservice HTTP error responses.
 */
export function extractApiError(err: unknown): ParsedHttpError {
  if (!(err instanceof HttpErrorResponse)) {
    const fallback = err instanceof Error ? err.message : 'An unexpected error occurred.';
    return { status: 0, message: fallback };
  }

  if (err.status === 0 || err.status === 502 || err.status === 504) {
    return {
      status: err.status,
      message:
        'Cannot reach the API server. Please try again in a moment, or ensure Eureka, API Gateway, and backend services are running.',
    };
  }

  let body: Partial<ApiErrorResponse> | null = null;

  if (err.error && typeof err.error === 'object') {
    body = err.error as Partial<ApiErrorResponse>;
  } else if (typeof err.error === 'string' && err.error.trim().startsWith('{')) {
    try {
      body = JSON.parse(err.error) as Partial<ApiErrorResponse>;
    } catch {
      body = null;
    }
  }

  if (body?.message) {
    return {
      status: err.status,
      message: body.message,
      fieldErrors: body.fieldErrors,
    };
  }

  if (typeof err.error === 'string' && err.error.trim().length > 0) {
    return { status: err.status, message: err.error.trim() };
  }

  if (err.status === 401) {
    return {
      status: 401,
      message: 'Authentication failed or session expired. Please sign in again.',
    };
  }

  if (err.status === 403) {
    return {
      status: 403,
      message: 'Access denied. You do not have permission for this action.',
    };
  }

  return {
    status: err.status,
    message: err.message || `Request failed with status ${err.status}`,
  };
}
