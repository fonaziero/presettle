import { Component, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';

import { ReviewApi } from '../api/review-api';
import { ReviewStatus, ReviewSummary } from '../api/review.models';
import { ReviewTable } from './review-table';

/** Every review case, newest first, searchable by id, name or account. */
@Component({
  selector: 'app-history',
  imports: [ReactiveFormsModule, ReviewTable],
  template: `
    <header class="page-header">
      <h1>History</h1>
      <span class="muted">{{ total() }} case(s)</span>
    </header>
    <form class="filters" [formGroup]="filters" (ngSubmit)="search(0)">
      <input formControlName="q" placeholder="End-to-end id, message id, name or account" aria-label="Search" />
      <select formControlName="status" aria-label="Status">
        <option value="">Any status</option>
        <option value="PENDING">Pending</option>
        <option value="APPROVED">Approved</option>
        <option value="REJECTED">Rejected</option>
      </select>
      <button type="submit">Search</button>
    </form>
    @if (error()) {
      <p class="error" role="alert">{{ error() }}</p>
    }
    <app-review-table [items]="items()" emptyText="No cases match." />
    <nav class="pager">
      <button type="button" (click)="search(page() - 1)" [disabled]="page() === 0">Previous</button>
      <span class="muted">Page {{ page() + 1 }} of {{ pages() }}</span>
      <button type="button" (click)="search(page() + 1)" [disabled]="page() + 1 >= pages()">Next</button>
    </nav>
  `,
})
export class History {
  private static readonly SIZE = 20;
  private readonly api = inject(ReviewApi);

  protected readonly items = signal<ReviewSummary[]>([]);
  protected readonly total = signal(0);
  protected readonly page = signal(0);
  protected readonly pages = signal(1);
  protected readonly error = signal('');
  protected readonly filters = new FormGroup({
    q: new FormControl('', { nonNullable: true }),
    status: new FormControl<ReviewStatus | ''>('', { nonNullable: true }),
  });

  constructor() {
    this.search(0);
  }

  search(page: number): void {
    const { q, status } = this.filters.getRawValue();
    this.api.list({ q, status: status || undefined, page, size: History.SIZE }).subscribe({
      next: (result) => {
        this.items.set(result.items);
        this.total.set(result.total);
        this.page.set(result.page);
        this.pages.set(Math.max(1, Math.ceil(result.total / History.SIZE)));
        this.error.set('');
      },
      error: () => this.error.set('Could not load the history.'),
    });
  }
}
