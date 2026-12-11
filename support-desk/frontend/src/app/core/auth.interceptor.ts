import { HttpErrorResponse, HttpInterceptorFn, HttpRequest } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, switchMap, throwError } from 'rxjs';
import { AuthService } from './auth.service';
import { API_URL } from './config';

const withToken = (req: HttpRequest<unknown>, token: string | null) =>
  token ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : req;

/**
 * Adds the bearer token to API calls. On 401 it performs ONE silent refresh (cookie-based) and
 * replays the request; if refresh fails the user is sent to the login page.
 */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthService);
  const router = inject(Router);

  const isApi = req.url.startsWith(API_URL);
  const isAuthCall = req.url.includes('/api/auth/');
  if (!isApi || isAuthCall) {
    return next(req);
  }

  return next(withToken(req, auth.token)).pipe(
    catchError((err: unknown) => {
      if (!(err instanceof HttpErrorResponse) || err.status !== 401) {
        return throwError(() => err);
      }
      return auth.refresh().pipe(
        switchMap((fresh) => {
          if (!fresh) {
            void router.navigate(['/login']);
            return throwError(() => err);
          }
          return next(withToken(req, fresh));
        }),
      );
    }),
  );
};
