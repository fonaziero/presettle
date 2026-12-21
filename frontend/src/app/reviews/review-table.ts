import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, input } from '@angular/core';
import { RouterLink } from '@angular/router';

import { ReviewSummary } from '../api/review.models';
import { RuleLabelPipe } from './rule-label.pipe';

/** Table of review cases shared by the queue and the history. */
@Component({
  selector: 'app-review-table',
  imports: [CurrencyPipe, DatePipe, RouterLink, RuleLabelPipe],
  template: `
    <table>
      <caption class="visually-hidden">Review cases</caption>
      <thead>
        <tr>
          <th scope="col">Screened</th>
          <th scope="col" class="number">Amount</th>
          <th scope="col">Debtor</th>
          <th scope="col">Creditor</th>
          <th scope="col">Rules</th>
          <th scope="col">Status</th>
        </tr>
      </thead>
      <tbody>
        @for (item of items(); track item.screeningId) {
          <tr>
            <td><a [routerLink]="['/reviews', item.screeningId]">{{ item.screenedAt | date: 'MMM d, HH:mm:ss' }}</a></td>
            <td class="number">{{ item.amount | currency: item.currency }}</td>
            <td>{{ item.debtorName ?? '—' }}<br /><small class="muted">{{ item.debtorAccount }}</small></td>
            <td>{{ item.creditorName ?? '—' }}<br /><small class="muted">{{ item.creditorAccount }}</small></td>
            <td>
              @for (rule of item.rules; track rule) {
                <span class="chip">{{ rule | ruleLabel }}</span>
              }
            </td>
            <td><span class="status" [class]="item.status.toLowerCase()">{{ item.status }}</span></td>
          </tr>
        } @empty {
          <tr><td colspan="6" class="empty">{{ emptyText() }}</td></tr>
        }
      </tbody>
    </table>
  `,
})
export class ReviewTable {
  readonly items = input.required<ReviewSummary[]>();
  readonly emptyText = input('Nothing here.');
}
