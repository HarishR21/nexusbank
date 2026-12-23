import { inject } from '@angular/core';
import {
  HttpErrorResponse,
  HttpInterceptorFn,
  HttpXsrfTokenExtractor,
  provideHttpClient,
  withInterceptors,
} from '@angular/common/http';
import { provideApi } from '@nb/api';
import { catchError, throwError } from 'rxjs';

const uuid = /^[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}$/i;

export class PortalError extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    readonly correlationId: string,
  ) {
    super(
      status === 401
        ? 'Sign in to continue.'
        : status === 403
          ? 'This action is not permitted.'
          : 'The request could not be completed. Check its status before trying again.',
    );
  }
}

const portalRequest: HttpInterceptorFn = (request, next) => {
  const url = new URL(request.url, document.baseURI);
  if (url.origin !== location.origin || !url.pathname.startsWith('/api/v1/')) return next(request);

  const supplied = request.headers.get('X-Correlation-ID');
  const correlation = supplied && uuid.test(supplied) ? supplied : crypto.randomUUID();
  let headers = request.headers.set('X-Correlation-ID', correlation);
  if (!['GET', 'HEAD', 'OPTIONS'].includes(request.method)) {
    const token = inject(HttpXsrfTokenExtractor).getToken();
    if (!token) return throwError(() => new PortalError(0, 'CSRF_REQUIRED', correlation));
    headers = headers.set('X-XSRF-TOKEN', token);
    // The generated client carries the confirmation key. Never create one per HTTP attempt.
    if (request.method === 'POST' && url.pathname === '/api/v1/transfers') {
      const keys = headers.getAll('Idempotency-Key');
      if (keys?.length !== 1 || !uuid.test(keys[0])) {
        return throwError(() => new PortalError(0, 'COMMAND_KEY_REQUIRED', correlation));
      }
    }
  }
  return next(request.clone({ headers })).pipe(
    catchError((error: unknown) => {
      if (!(error instanceof HttpErrorResponse)) return throwError(() => error);
      const problem = error.error;
      const reference = error.headers.get('X-Correlation-ID') ?? problem?.correlationId;
      const code =
        typeof problem?.code === 'string' && /^[A-Z][A-Z0-9_]{0,63}$/.test(problem.code)
          ? problem.code
          : 'REQUEST_FAILED';
      return throwError(
        () =>
          new PortalError(
            error.status,
            code,
            typeof reference === 'string' && uuid.test(reference) ? reference : correlation,
          ),
      );
    }),
  );
};

export function providePortalHttp() {
  return [provideApi('/api/v1'), provideHttpClient(withInterceptors([portalRequest]))];
}
