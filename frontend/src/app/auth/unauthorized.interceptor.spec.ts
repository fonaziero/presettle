import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';

import { Session } from './session';
import { unauthorizedInterceptor } from './unauthorized.interceptor';

describe('unauthorizedInterceptor', () => {
  let http: HttpClient;
  let backend: HttpTestingController;
  let session: { expired: ReturnType<typeof vi.fn> };
  let navigate: ReturnType<typeof vi.spyOn>;

  beforeEach(() => {
    session = { expired: vi.fn() };
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([unauthorizedInterceptor])),
        provideHttpClientTesting(),
        { provide: Session, useValue: session },
      ],
    });
    http = TestBed.inject(HttpClient);
    backend = TestBed.inject(HttpTestingController);
    navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
  });

  afterEach(() => backend.verify());

  function request(url: string, status: number): unknown {
    let error: unknown;
    http.get(url).subscribe({ error: (e: unknown) => (error = e) });
    backend.expectOne(url).flush(null, { status, statusText: 'Error' });
    return error;
  }

  it('forgets the session and goes to the login page on a 401', () => {
    const error = request('/api/reviews', 401);

    expect(session.expired).toHaveBeenCalled();
    expect(navigate).toHaveBeenCalledWith(['/login']);
    expect(error).toBeDefined();
  });

  it('leaves a failed login to the login page', () => {
    request('/api/login', 401);

    expect(session.expired).not.toHaveBeenCalled();
    expect(navigate).not.toHaveBeenCalled();
  });

  it('passes other errors through untouched', () => {
    const error = request('/api/reviews', 500);

    expect(session.expired).not.toHaveBeenCalled();
    expect(navigate).not.toHaveBeenCalled();
    expect(error).toBeDefined();
  });
});
