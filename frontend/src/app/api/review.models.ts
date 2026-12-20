/** Shapes of the dashboard API (backend: review module, /api/reviews). */

export type ReviewStatus = 'PENDING' | 'APPROVED' | 'REJECTED';
export type Outcome = 'APPROVE' | 'REJECT';

export interface ReviewSummary {
  screeningId: string;
  endToEndId: string;
  amount: number;
  currency: string;
  debtorName: string | null;
  debtorAccount: string;
  creditorName: string | null;
  creditorAccount: string;
  rules: string[];
  status: ReviewStatus;
  screenedAt: string;
  decidedBy: string | null;
  decidedAt: string | null;
}

export interface RuleHit {
  rule: string;
  action: 'REVIEW' | 'BLOCK';
  reason: string;
}

export interface AuditEvent {
  occurredAt: string;
  actor: string;
  action: string;
  details: string | null;
}

export interface ReviewDetail {
  summary: ReviewSummary;
  clientId: string;
  messageId: string;
  note: string | null;
  ruleHits: RuleHit[];
  auditTrail: AuditEvent[];
}

export interface Page<T> {
  items: T[];
  total: number;
  page: number;
  size: number;
}

export interface SessionInfo {
  authenticated: boolean;
  username?: string;
}
