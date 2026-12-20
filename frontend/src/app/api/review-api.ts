import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { Outcome, Page, ReviewDetail, ReviewStatus, ReviewSummary, SessionInfo } from './review.models';

/**
 * Client for the dashboard API. Requests are relative (/api/...), so Angular's HttpClient sends the
 * session cookie and the X-XSRF-TOKEN header the backend expects for state-changing calls.
 */
@Injectable({ providedIn: 'root' })
export class ReviewApi {
  private readonly http = inject(HttpClient);

  session(): Observable<SessionInfo> {
    return this.http.get<SessionInfo>('/api/session');
  }

  login(username: string, password: string): Observable<void> {
    const body = new HttpParams().set('username', username).set('password', password);
    return this.http.post<void>('/api/login', body.toString(), {
      headers: new HttpHeaders({ 'Content-Type': 'application/x-www-form-urlencoded' }),
    });
  }

  logout(): Observable<void> {
    return this.http.post<void>('/api/logout', null);
  }

  list(query: { status?: ReviewStatus; q?: string; page?: number; size?: number }): Observable<Page<ReviewSummary>> {
    let params = new HttpParams();
    for (const [key, value] of Object.entries(query)) {
      if (value !== undefined && value !== null && value !== '') {
        params = params.set(key, String(value));
      }
    }
    return this.http.get<Page<ReviewSummary>>('/api/reviews', { params });
  }

  get(screeningId: string): Observable<ReviewDetail> {
    return this.http.get<ReviewDetail>(`/api/reviews/${encodeURIComponent(screeningId)}`);
  }

  decide(screeningId: string, outcome: Outcome, note: string): Observable<ReviewDetail> {
    return this.http.post<ReviewDetail>(`/api/reviews/${encodeURIComponent(screeningId)}/decision`, {
      outcome,
      note,
    });
  }
}
