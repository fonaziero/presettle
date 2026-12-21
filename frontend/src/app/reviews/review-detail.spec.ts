import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';

import { ReviewApi } from '../api/review-api';
import { ReviewDetail as Detail } from '../api/review.models';
import { ReviewDetail } from './review-detail';

describe('ReviewDetail', () => {
  const pending: Detail = {
    summary: {
      screeningId: 'abc',
      endToEndId: 'E2E-1',
      amount: 9500,
      currency: 'USD',
      debtorName: 'Alex Example',
      debtorAccount: 'USABA:500000001/100200300',
      creditorName: 'Sam Sample',
      creditorAccount: 'USABA:500000002/400500600',
      rules: ['NEW_PAYEE'],
      status: 'PENDING',
      screenedAt: '2026-12-21T10:00:00Z',
      decidedBy: null,
      decidedAt: null,
    },
    clientId: 'demo-simulator',
    messageId: 'MSG-1',
    note: null,
    ruleHits: [{ rule: 'NEW_PAYEE', action: 'REVIEW', reason: 'First payment to this payee' }],
    auditTrail: [],
  };
  const approved: Detail = {
    ...pending,
    summary: {
      ...pending.summary,
      status: 'APPROVED',
      decidedBy: 'analyst',
      decidedAt: '2026-12-21T10:05:00Z',
    },
    note: 'Called the member',
  };

  let api: { get: ReturnType<typeof vi.fn>; decide: ReturnType<typeof vi.fn> };
  let fixture: ComponentFixture<ReviewDetail>;

  function render(): HTMLElement {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), { provide: ReviewApi, useValue: api }],
    });
    fixture = TestBed.createComponent(ReviewDetail);
    fixture.componentRef.setInput('id', 'abc');
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  function button(element: HTMLElement, label: string): HTMLButtonElement {
    const found = [...element.querySelectorAll('button')].find((b) =>
      b.textContent?.includes(label),
    );
    if (!found) throw new Error(`No button labelled ${label}`);
    return found;
  }

  function typeNote(element: HTMLElement, text: string): void {
    const note = element.querySelector('textarea')!;
    note.value = text;
    note.dispatchEvent(new Event('input'));
    fixture.detectChanges();
  }

  beforeEach(() => {
    api = { get: vi.fn().mockReturnValue(of(pending)), decide: vi.fn() };
  });

  it('loads the case and shows why it was held', () => {
    const element = render();

    expect(api.get).toHaveBeenCalledWith('abc');
    expect(element.textContent).toContain('First payment to this payee');
    expect(element.textContent).toContain('MSG-1');
  });

  it('needs a note before a decision can be made', () => {
    const element = render();

    expect(button(element, 'Approve').disabled).toBe(true);
    typeNote(element, '   ');
    expect(button(element, 'Approve').disabled).toBe(true);
    typeNote(element, 'Called the member');
    expect(button(element, 'Approve').disabled).toBe(false);
  });

  it('records the decision with the trimmed note and shows the result', () => {
    api.decide.mockReturnValue(of(approved));
    const element = render();

    typeNote(element, '  Called the member  ');
    button(element, 'Approve').click();
    fixture.detectChanges();

    expect(api.decide).toHaveBeenCalledWith('abc', 'APPROVE', 'Called the member');
    expect(element.textContent).toContain('APPROVED');
    expect(element.querySelector('textarea')).toBeNull();
  });

  it('explains when another analyst decided first, and reloads the case', () => {
    api.decide.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 409 })));
    const element = render();
    api.get.mockReturnValue(of(approved));

    typeNote(element, 'Scam confirmed');
    button(element, 'Reject').click();
    fixture.detectChanges();

    expect(element.textContent).toContain('Another analyst has already decided this case.');
    expect(api.get).toHaveBeenCalledTimes(2);
    expect(element.textContent).toContain('APPROVED');
  });

  it('says so when the case cannot be loaded', () => {
    api.get.mockReturnValue(throwError(() => new Error('offline')));
    const element = render();

    expect(element.textContent).toContain('Could not load this case.');
  });
});
