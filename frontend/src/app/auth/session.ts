import { Injectable, computed, inject, signal } from '@angular/core';
import { Observable, map, switchMap, tap } from 'rxjs';

import { ReviewApi } from '../api/review-api';

/** Who is logged in. Unknown (undefined) until the backend has been asked once. */
@Injectable({ providedIn: 'root' })
export class Session {
  private readonly api = inject(ReviewApi);
  private readonly user = signal<string | null | undefined>(undefined);

  readonly username = this.user.asReadonly();
  readonly loggedIn = computed(() => !!this.user());

  /** Asks the backend; also makes it hand out the CSRF cookie needed to log in. */
  refresh(): Observable<boolean> {
    return this.api.session().pipe(
      tap((info) => this.user.set(info.authenticated ? (info.username ?? null) : null)),
      map((info) => info.authenticated),
    );
  }

  login(username: string, password: string): Observable<boolean> {
    return this.api.login(username, password).pipe(switchMap(() => this.refresh()));
  }

  logout(): Observable<void> {
    return this.api.logout().pipe(tap(() => this.user.set(null)));
  }

  /** The backend said 401: the session expired or never existed. */
  expired(): void {
    this.user.set(null);
  }
}
