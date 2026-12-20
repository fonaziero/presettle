import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { catchError, map, of } from 'rxjs';

import { Session } from './session';

/** Lets logged-in analysts through; sends everyone else to the login page. */
export const authGuard: CanActivateFn = () => {
  const session = inject(Session);
  const router = inject(Router);
  if (session.loggedIn()) {
    return true;
  }
  return session.refresh().pipe(
    map((loggedIn) => loggedIn || router.createUrlTree(['/login'])),
    catchError(() => of(router.createUrlTree(['/login']))),
  );
};
