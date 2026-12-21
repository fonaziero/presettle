import { Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { EMPTY, catchError, switchMap, timer } from 'rxjs';

import { ReviewApi } from '../api/review-api';
import { ReviewSummary } from '../api/review.models';
import { ReviewTable } from './review-table';

/** Payments held for review, oldest first. Refreshes every few seconds. */
@Component({
  selector: 'app-queue',
  imports: [ReviewTable],
  template: `
    <header class="page-header">
      <h1>Review queue</h1>
      <span class="muted">{{ total() }} pending · oldest first · refreshes every 5 s</span>
    </header>
    @if (error()) {
      <p class="error" role="alert">{{ error() }}</p>
    }
    <app-review-table [items]="items()" emptyText="No payments waiting for review." />
  `,
})
export class Queue {
  private readonly api = inject(ReviewApi);

  protected readonly items = signal<ReviewSummary[]>([]);
  protected readonly total = signal(0);
  protected readonly error = signal('');

  constructor() {
    timer(0, 5000)
      .pipe(
        // The error is caught per request: if it reached the timer, the queue would stop refreshing for good.
        switchMap(() =>
          this.api.list({ status: 'PENDING', size: 100 }).pipe(
            catchError(() => {
              this.error.set('Could not load the queue.');
              return EMPTY;
            }),
          ),
        ),
        takeUntilDestroyed(inject(DestroyRef)),
      )
      .subscribe((page) => {
        this.items.set(page.items);
        this.total.set(page.total);
        this.error.set('');
      });
  }
}
