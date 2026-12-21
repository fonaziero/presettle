import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';

import { Session } from '../auth/session';
import { Login } from './login';

describe('Login', () => {
  let session: { refresh: ReturnType<typeof vi.fn>; login: ReturnType<typeof vi.fn> };
  let navigate: ReturnType<typeof vi.spyOn>;

  function render(): HTMLElement {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), { provide: Session, useValue: session }],
    });
    navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const fixture = TestBed.createComponent(Login);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  function signIn(element: HTMLElement, username: string, password: string): void {
    const [user, pass] = [...element.querySelectorAll('input')];
    user.value = username;
    user.dispatchEvent(new Event('input'));
    pass.value = password;
    pass.dispatchEvent(new Event('input'));
    element.querySelector('form')!.dispatchEvent(new Event('submit'));
  }

  beforeEach(() => {
    session = { refresh: vi.fn().mockReturnValue(of(false)), login: vi.fn() };
  });

  it('goes straight to the queue when already logged in', () => {
    session.refresh.mockReturnValue(of(true));
    render();

    expect(navigate).toHaveBeenCalledWith(['/queue']);
  });

  it('signs in and goes to the queue', () => {
    session.login.mockReturnValue(of(true));
    const element = render();

    signIn(element, 'analyst', 'analyst');

    expect(session.login).toHaveBeenCalledWith('analyst', 'analyst');
    expect(navigate).toHaveBeenCalledWith(['/queue']);
  });

  it('says so when the username or password is wrong', () => {
    session.login.mockReturnValue(throwError(() => new Error('401')));
    const element = render();

    signIn(element, 'analyst', 'wrong');
    TestBed.tick();

    expect(element.textContent).toContain('Wrong username or password.');
    expect(navigate).not.toHaveBeenCalled();
  });

  it('says so when the backend cannot be reached', () => {
    session.refresh.mockReturnValue(throwError(() => new Error('offline')));
    const element = render();
    TestBed.tick();

    expect(element.textContent).toContain('Cannot reach the Presettle backend.');
  });
});
