/*
 * Formatting for money, account numbers and dates.
 * The bank runs on Dhaka time (the backend's business time zone), so dates are shown in it too.
 */

export const BUSINESS_TIME_ZONE = 'Asia/Dhaka';
const LOCALE = 'en-BD';

const moneyFormatters = new Map<string, Intl.NumberFormat>();
function moneyFormatter(currency: string): Intl.NumberFormat {
  let formatter = moneyFormatters.get(currency);
  if (!formatter) {
    formatter = new Intl.NumberFormat(LOCALE, {
      style: 'currency',
      currency,
      currencyDisplay: 'narrowSymbol',
      minimumFractionDigits: 2,
      maximumFractionDigits: 2,
    });
    moneyFormatters.set(currency, formatter);
  }
  return formatter;
}

/**
 * 1250.5 -> "৳1,250.50". With sign: true, adds "+" or "−" (a real minus sign).
 * The sign means the meaning is never carried by colour alone.
 */
export function formatMoney(amount: number, currency = 'BDT', options: { sign?: boolean } = {}): string {
  const formatted = moneyFormatter(currency).format(Math.abs(amount));
  if (amount < 0) return `−${formatted}`;
  if (options.sign && amount > 0) return `+${formatted}`;
  return formatted;
}

/** Splits money into its whole and fraction parts so big balances can show the pence smaller. */
export function splitMoney(amount: number, currency = 'BDT'): { whole: string; fraction: string } {
  const formatted = formatMoney(amount, currency);
  const dot = formatted.lastIndexOf('.');
  return dot === -1 ? { whole: formatted, fraction: '' } : { whole: formatted.slice(0, dot), fraction: formatted.slice(dot) };
}

/** "1234567890128" -> "1234 5678 9012 8" for easier reading aloud and checking. */
export function formatAccountNumber(accountNumber: string): string {
  return accountNumber.replace(/(\d{4})(?=\d)/g, '$1 ');
}

/** Last four digits, e.g. "·· 0128", for compact lists. */
export function shortAccountNumber(accountNumber: string): string {
  return `·· ${accountNumber.slice(-4)}`;
}

export const ACCOUNT_TYPE_LABEL = { SAVINGS: 'Savings', CURRENT: 'Current' } as const;

const dateFormat = new Intl.DateTimeFormat('en-GB', {
  timeZone: BUSINESS_TIME_ZONE,
  day: 'numeric',
  month: 'short',
  year: 'numeric',
});
const timeFormat = new Intl.DateTimeFormat('en-GB', {
  timeZone: BUSINESS_TIME_ZONE,
  hour: '2-digit',
  minute: '2-digit',
});
const weekdayFormat = new Intl.DateTimeFormat('en-GB', {
  timeZone: BUSINESS_TIME_ZONE,
  weekday: 'long',
  day: 'numeric',
  month: 'long',
});
const isoDateFormat = new Intl.DateTimeFormat('en-CA', { timeZone: BUSINESS_TIME_ZONE });

export const formatDate = (iso: string) => dateFormat.format(new Date(iso));
export const formatTime = (iso: string) => timeFormat.format(new Date(iso));
export const formatDateTime = (iso: string) => `${formatDate(iso)}, ${formatTime(iso)}`;
export const formatLongDate = (date: Date) => weekdayFormat.format(date);

/** The calendar day (yyyy-mm-dd) an instant falls on in the bank's time zone. */
export function businessDate(instant: Date | string): string {
  return isoDateFormat.format(typeof instant === 'string' ? new Date(instant) : instant);
}

export function todayBusinessDate(): string {
  return businessDate(new Date());
}

/** Adds whole days to a yyyy-mm-dd date. Works on the calendar date, so time zones don't matter. */
export function addDays(isoDate: string, days: number): string {
  const [y, m, d] = isoDate.split('-').map(Number) as [number, number, number];
  const date = new Date(Date.UTC(y, m - 1, d + days));
  return date.toISOString().slice(0, 10);
}

/** "Today", "Yesterday" or "Mon 8 Dec" for grouping activity lists by day. */
export function dayLabel(isoDate: string, today = todayBusinessDate()): string {
  if (isoDate === today) return 'Today';
  if (isoDate === addDays(today, -1)) return 'Yesterday';
  const [y, m, d] = isoDate.split('-').map(Number) as [number, number, number];
  return new Intl.DateTimeFormat('en-GB', { timeZone: 'UTC', weekday: 'short', day: 'numeric', month: 'short' })
    .format(new Date(Date.UTC(y, m - 1, d)));
}

/** Short axis label for a yyyy-mm-dd date, e.g. "8 Dec". */
export function shortDayLabel(isoDate: string): string {
  const [y, m, d] = isoDate.split('-').map(Number) as [number, number, number];
  return new Intl.DateTimeFormat('en-GB', { timeZone: 'UTC', day: 'numeric', month: 'short' })
    .format(new Date(Date.UTC(y, m - 1, d)));
}

/** "Good morning" / "Good afternoon" / "Good evening" in the bank's time zone. */
export function greeting(now = new Date()): string {
  const hour = Number(new Intl.DateTimeFormat('en-GB', { timeZone: BUSINESS_TIME_ZONE, hour: 'numeric', hourCycle: 'h23' }).format(now));
  if (hour < 12) return 'Good morning';
  if (hour < 17) return 'Good afternoon';
  return 'Good evening';
}

export const TRANSACTION_TYPE_LABEL = { DEPOSIT: 'Deposit', WITHDRAWAL: 'Withdrawal', TRANSFER: 'Transfer' } as const;

/** "ACCOUNT_FROZEN" -> "Account frozen" */
export function humanize(code: string): string {
  const text = code.toLowerCase().replace(/_/g, ' ');
  return text.charAt(0).toUpperCase() + text.slice(1);
}
