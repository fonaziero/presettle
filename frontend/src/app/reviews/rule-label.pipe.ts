import { Pipe, PipeTransform } from '@angular/core';

const LABELS: Record<string, string> = {
  AMOUNT_LIMIT: 'Amount limit',
  VELOCITY: 'Velocity',
  NEW_PAYEE: 'New payee',
  DENY_LIST: 'Deny list',
};

/** Human-readable rule names, e.g. NEW_PAYEE -> "New payee". */
@Pipe({ name: 'ruleLabel' })
export class RuleLabelPipe implements PipeTransform {
  transform(rule: string): string {
    return LABELS[rule] ?? rule;
  }
}
