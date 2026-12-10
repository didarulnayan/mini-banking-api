import { addDays, businessDate, dayLabel, formatAccountNumber, formatMoney, splitMoney } from './format';

describe('formatMoney', () => {
  it('formats taka with grouping and two decimals', () => {
    expect(formatMoney(1250000.5)).toBe('৳1,250,000.50');
  });
  it('uses a real minus sign and an optional plus sign', () => {
    expect(formatMoney(-42)).toBe('−৳42.00');
    expect(formatMoney(42, 'BDT', { sign: true })).toBe('+৳42.00');
    expect(formatMoney(0, 'BDT', { sign: true })).toBe('৳0.00');
  });
  it('splits the fraction off for large balance displays', () => {
    expect(splitMoney(1234.5)).toEqual({ whole: '৳1,234', fraction: '.50' });
  });
});

describe('dates', () => {
  it('uses the Dhaka calendar day (UTC+6)', () => {
    expect(businessDate('2026-12-10T18:30:00Z')).toBe('2026-12-11');
    expect(businessDate('2026-12-10T17:59:00Z')).toBe('2026-12-10');
  });
  it('adds days across month ends', () => {
    expect(addDays('2026-12-31', 1)).toBe('2027-01-01');
    expect(addDays('2026-03-01', -1)).toBe('2026-02-28');
  });
  it('labels today and yesterday', () => {
    expect(dayLabel('2026-12-11', '2026-12-11')).toBe('Today');
    expect(dayLabel('2026-12-10', '2026-12-11')).toBe('Yesterday');
    expect(dayLabel('2026-12-08', '2026-12-11')).toBe('Tue 8 Dec');
  });
});

it('groups account numbers in fours', () => {
  expect(formatAccountNumber('1234567890128')).toBe('1234 5678 9012 8');
});
