import { CurrencyPipe, DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, input, signal, effect } from '@angular/core';
import { FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { ReviewApi } from '../api/review-api';
import { Outcome, ReviewDetail as Detail } from '../api/review.models';
import { RuleLabelPipe } from './rule-label.pipe';

/** One case: the payment, why it was held, the audit trail, and the approve/reject decision. */
@Component({
  selector: 'app-review-detail',
  imports: [CurrencyPipe, DatePipe, ReactiveFormsModule, RouterLink, RuleLabelPipe],
  template: `
    <a routerLink="/queue" class="back">← Back to the queue</a>
    @if (error()) {
      <p class="error" role="alert">{{ error() }}</p>
    }
    @if (detail(); as d) {
      <header class="page-header">
        <h1>{{ d.summary.amount | currency: d.summary.currency }}</h1>
        <span class="status" [class]="d.summary.status.toLowerCase()">{{ d.summary.status }}</span>
      </header>

      <section class="grid">
        <div class="card">
          <h2>Payment</h2>
          <dl>
            <dt>Debtor</dt>
            <dd>{{ d.summary.debtorName ?? '—' }}<br /><small class="muted">{{ d.summary.debtorAccount }}</small></dd>
            <dt>Creditor</dt>
            <dd>{{ d.summary.creditorName ?? '—' }}<br /><small class="muted">{{ d.summary.creditorAccount }}</small></dd>
            <dt>End-to-end id</dt>
            <dd><code>{{ d.summary.endToEndId }}</code></dd>
            <dt>Message id</dt>
            <dd><code>{{ d.messageId }}</code></dd>
            <dt>Screened</dt>
            <dd>{{ d.summary.screenedAt | date: 'medium' }} by <code>{{ d.clientId }}</code></dd>
          </dl>
        </div>

        <div class="card">
          <h2>Why it was held</h2>
          <ul class="hits">
            @for (hit of d.ruleHits; track hit.rule) {
              <li>
                <span class="chip" [class.block]="hit.action === 'BLOCK'">{{ hit.rule | ruleLabel }} · {{ hit.action }}</span>
                <p>{{ hit.reason }}</p>
              </li>
            }
          </ul>
        </div>
      </section>

      @if (d.summary.status === 'PENDING') {
        <section class="card">
          <h2>Decision</h2>
          <label>
            Note (required)
            <textarea [formControl]="note" rows="3" maxlength="2000"
              placeholder="What did you check? e.g. called the member, confirmed the payee"></textarea>
          </label>
          <div class="actions">
            <button type="button" class="primary" (click)="decide('APPROVE')" [disabled]="note.invalid || busy()">
              Approve (release payment)
            </button>
            <button type="button" class="danger" (click)="decide('REJECT')" [disabled]="note.invalid || busy()">
              Reject
            </button>
          </div>
        </section>
      } @else {
        <section class="card">
          <h2>Decision</h2>
          <p>
            <strong>{{ d.summary.status }}</strong> by {{ d.summary.decidedBy }} on {{ d.summary.decidedAt | date: 'medium' }}
          </p>
          <p class="note">{{ d.note }}</p>
        </section>
      }

      <section class="card">
        <h2>Audit trail</h2>
        <ol class="audit">
          @for (event of d.auditTrail; track $index) {
            <li>
              <span class="muted">{{ event.occurredAt | date: 'medium' }}</span> ·
              <strong>{{ event.action }}</strong> by {{ event.actor }}
              @if (event.details) {
                <p>{{ event.details }}</p>
              }
            </li>
          }
        </ol>
      </section>
    }
  `,
})
export class ReviewDetail {
  private readonly api = inject(ReviewApi);

  /** Bound from the route parameter (withComponentInputBinding). */
  readonly id = input.required<string>();

  protected readonly detail = signal<Detail | null>(null);
  protected readonly error = signal('');
  protected readonly busy = signal(false);
  protected readonly note = new FormControl('', {
    nonNullable: true,
    validators: [Validators.required, Validators.pattern(/\S/), Validators.maxLength(2000)],
  });

  constructor() {
    effect(() => this.load(this.id()));
  }

  decide(outcome: Outcome): void {
    this.busy.set(true);
    this.api.decide(this.id(), outcome, this.note.value.trim()).subscribe({
      next: (detail) => {
        this.detail.set(detail);
        this.busy.set(false);
        this.error.set('');
      },
      error: (error: unknown) => {
        this.busy.set(false);
        this.error.set(
          error instanceof HttpErrorResponse && error.status === 409
            ? 'Another analyst has already decided this case.'
            : 'Could not record the decision.',
        );
        this.load(this.id());
      },
    });
  }

  private load(id: string): void {
    this.api.get(id).subscribe({
      next: (detail) => this.detail.set(detail),
      error: () => this.error.set('Could not load this case.'),
    });
  }
}
