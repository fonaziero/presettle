import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { ReviewApi } from './review-api';

describe('ReviewApi', () => {
  let api: ReviewApi;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    api = TestBed.inject(ReviewApi);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('logs in with a form-encoded body, as Spring Security expects', () => {
    api.login('analyst', 'p&ss').subscribe();

    const request = http.expectOne('/api/login');
    expect(request.request.method).toBe('POST');
    expect(request.request.headers.get('Content-Type')).toBe('application/x-www-form-urlencoded');
    expect(request.request.body).toBe('username=analyst&password=p%26ss');
    request.flush(null, { status: 204, statusText: 'No Content' });
  });

  it('leaves out empty filters when listing', () => {
    api.list({ status: 'PENDING', q: '', page: 0, size: 20 }).subscribe();

    const request = http.expectOne((r) => r.url === '/api/reviews');
    expect(request.request.params.keys().sort()).toEqual(['page', 'size', 'status']);
    request.flush({ items: [], total: 0, page: 0, size: 20 });
  });

  it('posts a decision with outcome and note', () => {
    api.decide('abc', 'REJECT', 'Scam confirmed').subscribe();

    const request = http.expectOne('/api/reviews/abc/decision');
    expect(request.request.body).toEqual({ outcome: 'REJECT', note: 'Scam confirmed' });
    request.flush({});
  });
});
