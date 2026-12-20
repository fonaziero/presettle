import { Component, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';

import { Session } from '../auth/session';

@Component({
  selector: 'app-login',
  imports: [ReactiveFormsModule],
  template: `
    <main class="login">
      <form [formGroup]="form" (ngSubmit)="submit()" class="card">
        <h1>Presettle</h1>
        <p class="muted">Analyst sign in</p>
        <label>
          Username
          <input formControlName="username" autocomplete="username" required />
        </label>
        <label>
          Password
          <input formControlName="password" type="password" autocomplete="current-password" required />
        </label>
        @if (error()) {
          <p class="error" role="alert">{{ error() }}</p>
        }
        <button type="submit" class="primary" [disabled]="form.invalid || busy()">Sign in</button>
      </form>
    </main>
  `,
  styles: `
    .login { display: grid; place-items: center; min-height: 100vh; }
    form { display: grid; gap: 1rem; width: min(22rem, 90vw); }
    h1 { margin: 0; }
    p.muted { margin: -0.75rem 0 0; }
  `,
})
export class Login {
  private readonly session = inject(Session);
  private readonly router = inject(Router);

  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly form = new FormGroup({
    username: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    password: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
  });

  constructor() {
    // Ask once so the backend sets the XSRF-TOKEN cookie the login request needs.
    this.session.refresh().subscribe({
      next: (loggedIn) => loggedIn && this.router.navigate(['/queue']),
      error: () => this.error.set('Cannot reach the Presettle backend.'),
    });
  }

  submit(): void {
    const { username, password } = this.form.getRawValue();
    this.busy.set(true);
    this.error.set('');
    this.session.login(username, password).subscribe({
      next: () => this.router.navigate(['/queue']),
      error: () => {
        this.busy.set(false);
        this.error.set('Wrong username or password.');
      },
    });
  }
}
