import { RuleLabelPipe } from './rule-label.pipe';

describe('RuleLabelPipe', () => {
  const pipe = new RuleLabelPipe();

  it('names known rules', () => {
    expect(pipe.transform('NEW_PAYEE')).toBe('New payee');
  });

  it('shows unknown rules as they are', () => {
    expect(pipe.transform('CUSTOM_RULE')).toBe('CUSTOM_RULE');
  });
});
