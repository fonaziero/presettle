import { EnvironmentInjector, runInInjectionContext, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import {
  ActivatedRouteSnapshot,
  Router,
  RouterStateSnapshot,
  UrlTree,
  provideRouter,
} from '@angular/router';
import { Observable, firstValueFrom, of, throwError } from 'rxjs';

import { authGuard } from './auth.guard';
import { Session } from './session';

describe('authGuard', () => {
  function runGuard(session: { loggedIn: () => boolean; refresh: () => Observable<boolean> }) {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), { provide: Session, useValue: session }],
    });
    return runInInjectionContext(TestBed.inject(EnvironmentInjector), () =>
      authGuard({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot),
    );
  }

  function loginTree(): UrlTree {
    return TestBed.inject(Router).createUrlTree(['/login']);
  }

  it('lets a logged-in analyst through without asking the backend', () => {
    const refresh = vi.fn();

    expect(runGuard({ loggedIn: signal(true), refresh })).toBe(true);
    expect(refresh).not.toHaveBeenCalled();
  });

  it('asks the backend once, then lets the analyst through', async () => {
    const result = runGuard({ loggedIn: signal(false), refresh: () => of(true) });

    expect(await firstValueFrom(result as Observable<boolean | UrlTree>)).toBe(true);
  });

  it('sends everyone else to the login page', async () => {
    const result = runGuard({ loggedIn: signal(false), refresh: () => of(false) });

    const tree = await firstValueFrom(result as Observable<boolean | UrlTree>);
    expect(tree.toString()).toBe(loginTree().toString());
  });

  it('sends the analyst to the login page when the backend cannot be reached', async () => {
    const result = runGuard({
      loggedIn: signal(false),
      refresh: () => throwError(() => new Error('offline')),
    });

    const tree = await firstValueFrom(result as Observable<boolean | UrlTree>);
    expect(tree.toString()).toBe(loginTree().toString());
  });
});
