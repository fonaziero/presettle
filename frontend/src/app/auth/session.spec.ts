import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { Session } from './session';

describe('Session', () => {
  let session: Session;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    session = TestBed.inject(Session);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('is unknown until the backend has been asked', () => {
    expect(session.username()).toBeUndefined();
    expect(session.loggedIn()).toBe(false);
  });

  it('remembers who is logged in after a refresh', () => {
    let result: boolean | undefined;
    session.refresh().subscribe((loggedIn) => (result = loggedIn));

    http.expectOne('/api/session').flush({ authenticated: true, username: 'analyst' });

    expect(result).toBe(true);
    expect(session.username()).toBe('analyst');
    expect(session.loggedIn()).toBe(true);
  });

  it('knows nobody is logged in when the backend says so', () => {
    let result: boolean | undefined;
    session.refresh().subscribe((loggedIn) => (result = loggedIn));

    http.expectOne('/api/session').flush({ authenticated: false });

    expect(result).toBe(false);
    expect(session.username()).toBeNull();
    expect(session.loggedIn()).toBe(false);
  });

  it('asks the backend who is logged in after a successful login', () => {
    let result: boolean | undefined;
    session.login('analyst', 'analyst').subscribe((loggedIn) => (result = loggedIn));

    http.expectOne('/api/login').flush(null, { status: 204, statusText: 'No Content' });
    http.expectOne('/api/session').flush({ authenticated: true, username: 'analyst' });

    expect(result).toBe(true);
    expect(session.username()).toBe('analyst');
  });

  it('does not ask who is logged in when the login fails', () => {
    let failed = false;
    session.login('analyst', 'wrong').subscribe({ error: () => (failed = true) });

    http.expectOne('/api/login').flush(null, { status: 401, statusText: 'Unauthorized' });

    expect(failed).toBe(true);
    expect(session.loggedIn()).toBe(false);
  });

  it('forgets the user on logout', () => {
    session.refresh().subscribe();
    http.expectOne('/api/session').flush({ authenticated: true, username: 'analyst' });

    session.logout().subscribe();
    http.expectOne('/api/logout').flush(null);

    expect(session.loggedIn()).toBe(false);
  });

  it('forgets the user when the session expired', () => {
    session.refresh().subscribe();
    http.expectOne('/api/session').flush({ authenticated: true, username: 'analyst' });

    session.expired();

    expect(session.loggedIn()).toBe(false);
  });
});
