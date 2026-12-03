import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { SessionStore } from './session';

/**
 * Adds the bearer token to API calls, and only to them (ADR-0009). When the API says the
 * token is no longer valid, signs out and asks the person to sign in again.
 */
export const authInterceptor: HttpInterceptorFn = (request, next) => {
  if (!request.url.startsWith('/api/')) {
    return next(request);
  }
  const session = inject(SessionStore);
  const router = inject(Router);
  const token = session.token();
  const authenticated = token
    ? request.clone({ setHeaders: { Authorization: `Bearer ${token}` } })
    : request;
  return next(authenticated).pipe(
    catchError((error: unknown) => {
      if (error instanceof HttpErrorResponse && error.status === 401 && token) {
        session.end();
        void router.navigate(['/sign-in'], { queryParams: { expired: 1 } });
      }
      return throwError(() => error);
    }),
  );
};

/** Pages for signed-in people: everyone else goes to sign in. */
export const signedIn: CanActivateFn = () =>
  inject(SessionStore).token() ? true : inject(Router).createUrlTree(['/sign-in']);

/** Sign in and sign up: someone already signed in goes home. */
export const signedOut: CanActivateFn = () =>
  inject(SessionStore).token() ? inject(Router).createUrlTree(['/']) : true;
