import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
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
    <app-review-table [items]="items()" [now]="now()" emptyText="No payments waiting for review." />
    <!-- The paragraph stays in the page and only its text changes: a live region that is created
         together with its text is not announced. -->
    <p class="muted" role="status">
      @if (hidden() > 0) {
        Showing the oldest {{ items().length }} of {{ total() }}. Decide these first, or search for
        a case in History.
      }
    </p>
  `,
})
export class Queue {
  private readonly api = inject(ReviewApi);

  protected readonly items = signal<ReviewSummary[]>([]);
  protected readonly total = signal(0);
  protected readonly error = signal('');
  /** The clock the waiting times are measured against: the queue's own refresh. */
  protected readonly now = signal(Date.now());
  /** Cases the queue does not show because the page holds only the oldest 100. */
  protected readonly hidden = computed(() => Math.max(0, this.total() - this.items().length));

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
        this.now.set(Date.now());
        this.error.set('');
      });
  }
}
