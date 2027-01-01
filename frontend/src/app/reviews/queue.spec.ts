import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';

import { ReviewApi } from '../api/review-api';
import { Page, ReviewSummary } from '../api/review.models';
import { Queue } from './queue';

describe('Queue', () => {
  const page: Page<ReviewSummary> = {
    items: [
      {
        screeningId: 'a1',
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
    ],
    total: 1,
    page: 0,
    size: 100,
  };

  beforeEach(() => vi.useFakeTimers());
  afterEach(() => vi.useRealTimers());

  /** The text of the queue's status paragraph: the live region the notice is announced from. */
  function status(fixture: ComponentFixture<Queue>): string {
    const region = (fixture.nativeElement as HTMLElement).querySelector('[role="status"]');
    return region?.textContent?.trim() ?? 'missing';
  }

  function render(list: ReturnType<typeof vi.fn>) {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), { provide: ReviewApi, useValue: { list } }],
    });
    const fixture = TestBed.createComponent(Queue);
    const text = () => {
      fixture.detectChanges();
      return (fixture.nativeElement as HTMLElement).textContent ?? '';
    };
    return { fixture, text };
  }

  it('lists the pending payments and refreshes every 5 seconds', () => {
    const list = vi.fn().mockReturnValue(of(page));
    const { fixture, text } = render(list);

    vi.advanceTimersByTime(0);
    expect(text()).toContain('1 pending');
    expect(list).toHaveBeenCalledWith({ status: 'PENDING', size: 100 });

    vi.advanceTimersByTime(5000);
    expect(list).toHaveBeenCalledTimes(2);
    fixture.destroy();
  });

  it('names the review table and scopes its column headers', () => {
    const list = vi.fn().mockReturnValue(of(page));
    const { fixture } = render(list);

    vi.advanceTimersByTime(0);
    fixture.detectChanges();
    const table = (fixture.nativeElement as HTMLElement).querySelector('table');
    expect(table?.caption?.textContent?.trim()).toBe('Review cases');
    const headers = Array.from(table?.querySelectorAll('thead th') ?? []);
    expect(headers.map((header) => header.textContent?.trim())).toEqual([
      'Screened',
      'Amount',
      'Debtor',
      'Creditor',
      'Rules',
      'Status',
    ]);
    expect(headers.every((header) => header.getAttribute('scope') === 'col')).toBe(true);
    fixture.destroy();
  });

  it('shows how long each pending case has waited, and keeps it current', () => {
    vi.setSystemTime(new Date('2026-12-21T10:12:00Z'));
    const list = vi.fn().mockReturnValue(of(page));
    const { fixture } = render(list);

    vi.advanceTimersByTime(0);
    fixture.detectChanges();
    const time = (fixture.nativeElement as HTMLElement).querySelector('time');
    // The exact instant stays available, the label is the wait.
    expect(time?.getAttribute('datetime')).toBe('2026-12-21T10:00:00Z');
    expect(time?.closest('td')?.textContent).toContain('waiting 12 min');

    // The queue refreshes every 5 seconds, so the wait follows the clock.
    vi.advanceTimersByTime(10 * 60 * 1000);
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('waiting 22 min');
    fixture.destroy();
  });

  it('says a longer wait in hours', () => {
    vi.setSystemTime(new Date('2026-12-21T12:05:00Z'));
    const list = vi.fn().mockReturnValue(of(page));
    const { fixture, text } = render(list);

    vi.advanceTimersByTime(0);
    expect(text()).toContain('waiting 2 h 5 min');
    fixture.destroy();
  });

  it('says when the queue shows only the oldest cases', () => {
    const cut = { ...page, total: 140 };
    const list = vi.fn().mockReturnValue(of(cut));
    const { fixture, text } = render(list);

    vi.advanceTimersByTime(0);
    expect(text()).toContain(
      'Showing the oldest 1 of 140. Decide these first, or search for a case in History.',
    );
    expect(status(fixture)).toContain('Showing the oldest 1 of 140');
    fixture.destroy();
  });

  it('keeps the notice out when the whole queue fits', () => {
    const list = vi.fn().mockReturnValue(of(page));
    const { fixture, text } = render(list);

    vi.advanceTimersByTime(0);
    expect(text()).not.toContain('Showing the oldest');
    expect(status(fixture)).toBe('');
    fixture.destroy();
  });

  it('holds the status paragraph from the first render, so its text is announced', () => {
    const list = vi.fn().mockReturnValue(of({ ...page, total: 140 }));
    const { fixture, text } = render(list);

    // Before the first response, and before the notice has any text.
    expect(status(fixture)).toBe('');
    vi.advanceTimersByTime(0);
    expect(status(fixture)).toContain('Showing the oldest 1 of 140');
    fixture.destroy();
  });

  it('keeps refreshing after a failed request', () => {
    const list = vi
      .fn()
      .mockReturnValueOnce(throwError(() => new Error('backend unavailable')))
      .mockReturnValue(of(page));
    const { fixture, text } = render(list);

    vi.advanceTimersByTime(0);
    expect(text()).toContain('Could not load the queue.');

    vi.advanceTimersByTime(5000);
    expect(list).toHaveBeenCalledTimes(2);
    expect(text()).not.toContain('Could not load the queue.');
    expect(text()).toContain('1 pending');
    fixture.destroy();
  });

  it('stops refreshing when the page is left', () => {
    const list = vi.fn().mockReturnValue(of(page));
    const { fixture } = render(list);

    vi.advanceTimersByTime(0);
    fixture.destroy();
    vi.advanceTimersByTime(15000);

    expect(list).toHaveBeenCalledTimes(1);
  });
});
