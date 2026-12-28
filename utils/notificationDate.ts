import { LocalCalendarDate, ResolvedReminderTime } from '../types/notifications';

const DATE_ONLY_REGEX = /^(\d{4})-(\d{2})-(\d{2})$/;
const TIME_REGEX = /^([01]\d|2[0-3]):([0-5]\d)$/;

export function isValidTimeString(value: string | null | undefined): value is string {
  return typeof value === 'string' && TIME_REGEX.test(value.trim());
}

export function parseTimeString(value: string | null | undefined): { hour: number; minute: number } {
  if (!isValidTimeString(value)) {
    return { hour: 9, minute: 0 };
  }
  const [h, m] = value.trim().split(':').map((n) => parseInt(n, 10));
  return { hour: h, minute: m };
}

export function formatTime24(hour: number, minute: number): string {
  const hh = String(Math.max(0, Math.min(23, hour))).padStart(2, '0');
  const mm = String(Math.max(0, Math.min(59, minute))).padStart(2, '0');
  return `${hh}:${mm}`;
}

export function formatTimeLabel(time24: string, locale: string = 'en-IN'): string {
  const { hour, minute } = parseTimeString(time24);
  try {
    const sample = new Date(Date.UTC(2027, 0, 1, hour, minute, 0));
    return new Intl.DateTimeFormat(locale, {
      hour: 'numeric',
      minute: '2-digit',
      timeZone: 'UTC',
    }).format(sample);
  } catch {
    const period = hour >= 12 ? 'PM' : 'AM';
    const h12 = hour % 12 === 0 ? 12 : hour % 12;
    return `${h12}:${String(minute).padStart(2, '0')} ${period}`;
  }
}

export function getDaysInCalendarMonth(year: number, month: number): number {
  return new Date(Date.UTC(year, month, 0)).getUTCDate();
}

export function isValidCalendarDate(date: LocalCalendarDate): boolean {
  if (
    !Number.isInteger(date.year) ||
    !Number.isInteger(date.month) ||
    !Number.isInteger(date.day)
  ) {
    return false;
  }
  if (date.month < 1 || date.month > 12) return false;
  if (date.day < 1) return false;
  return date.day <= getDaysInCalendarMonth(date.year, date.month);
}

export function toDateKey(date: LocalCalendarDate): string {
  const y = String(date.year).padStart(4, '0');
  const m = String(date.month).padStart(2, '0');
  const d = String(date.day).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

export function toMonthKey(date: LocalCalendarDate): string {
  return `${String(date.year).padStart(4, '0')}-${String(date.month).padStart(2, '0')}`;
}

export function compareCalendarDates(a: LocalCalendarDate, b: LocalCalendarDate): number {
  if (a.year !== b.year) return a.year - b.year;
  if (a.month !== b.month) return a.month - b.month;
  return a.day - b.day;
}

export function addCalendarDays(date: LocalCalendarDate, days: number): LocalCalendarDate {
  const dt = new Date(Date.UTC(date.year, date.month - 1, date.day + days));
  return {
    year: dt.getUTCFullYear(),
    month: dt.getUTCMonth() + 1,
    day: dt.getUTCDate(),
  };
}

export function addCalendarMonths(
  date: LocalCalendarDate,
  months: number,
  anchorDay: number = date.day
): LocalCalendarDate {
  const totalMonths = date.year * 12 + (date.month - 1) + months;
  const targetYear = Math.floor(totalMonths / 12);
  const targetMonth = (totalMonths % 12 + 12) % 12 + 1;
  const maxDay = getDaysInCalendarMonth(targetYear, targetMonth);
  const clampedDay = Math.min(Math.max(1, anchorDay), maxDay);
  return { year: targetYear, month: targetMonth, day: clampedDay };
}

export function addCalendarYears(
  date: LocalCalendarDate,
  years: number,
  anchorDay: number = date.day
): LocalCalendarDate {
  const targetYear = date.year + years;
  const targetMonth = date.month;
  const maxDay = getDaysInCalendarMonth(targetYear, targetMonth);
  const clampedDay = Math.min(Math.max(1, anchorDay), maxDay);
  return { year: targetYear, month: targetMonth, day: clampedDay };
}

export function diffCalendarDays(from: LocalCalendarDate, to: LocalCalendarDate): number {
  const fromUtc = Date.UTC(from.year, from.month - 1, from.day);
  const toUtc = Date.UTC(to.year, to.month - 1, to.day);
  return Math.round((toUtc - fromUtc) / 86400000);
}

export function getTimeZoneParts(
  instantMs: number,
  timeZone: string
): { year: number; month: number; day: number; hour: number; minute: number; second: number } {
  const date = new Date(instantMs);
  try {
    const formatter = new Intl.DateTimeFormat('en-CA', {
      timeZone,
      year: 'numeric',
      month: '2-digit',
      day: '2-digit',
      hour: '2-digit',
      minute: '2-digit',
      second: '2-digit',
      hourCycle: 'h23',
    });
    const parts = formatter.formatToParts(date);
    const get = (type: string) => {
      const found = parts.find((p) => p.type === type);
      return found ? parseInt(found.value, 10) : 0;
    };
    const rawHour = get('hour');
    return {
      year: get('year'),
      month: get('month'),
      day: get('day'),
      hour: rawHour === 24 ? 0 : rawHour,
      minute: get('minute'),
      second: get('second'),
    };
  } catch {
    return {
      year: date.getFullYear(),
      month: date.getMonth() + 1,
      day: date.getDate(),
      hour: date.getHours(),
      minute: date.getMinutes(),
      second: date.getSeconds(),
    };
  }
}

export function getCalendarDateFromMs(instantMs: number, timeZone: string): LocalCalendarDate {
  const p = getTimeZoneParts(instantMs, timeZone);
  return { year: p.year, month: p.month, day: p.day };
}

export function parseToLocalCalendarDate(
  raw: string | null | undefined,
  timeZone: string
): LocalCalendarDate | null {
  if (!raw || typeof raw !== 'string') return null;
  const trimmed = raw.trim();
  if (!trimmed) return null;

  const dateOnlyMatch = DATE_ONLY_REGEX.exec(trimmed);
  if (dateOnlyMatch) {
    const parsed: LocalCalendarDate = {
      year: parseInt(dateOnlyMatch[1], 10),
      month: parseInt(dateOnlyMatch[2], 10),
      day: parseInt(dateOnlyMatch[3], 10),
    };
    return isValidCalendarDate(parsed) ? parsed : null;
  }

  const dt = new Date(trimmed);
  if (isNaN(dt.getTime())) return null;
  const p = getTimeZoneParts(dt.getTime(), timeZone);
  const parsed: LocalCalendarDate = { year: p.year, month: p.month, day: p.day };
  return isValidCalendarDate(parsed) ? parsed : null;
}

export function formatShortLocalDate(
  date: LocalCalendarDate,
  locale: string = 'en-IN',
  includeYear: boolean = false
): string {
  try {
    const sample = new Date(Date.UTC(date.year, date.month - 1, date.day, 12, 0, 0));
    const options: Intl.DateTimeFormatOptions = includeYear
      ? { day: 'numeric', month: 'short', year: 'numeric', timeZone: 'UTC' }
      : { day: 'numeric', month: 'short', timeZone: 'UTC' };
    return new Intl.DateTimeFormat(locale, options).format(sample);
  } catch {
    const months = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
    const base = `${date.day} ${months[Math.max(0, Math.min(11, date.month - 1))]}`;
    return includeYear ? `${base} ${date.year}` : base;
  }
}

export function formatMonthName(
  year: number,
  month: number,
  locale: string = 'en-IN'
): string {
  try {
    const sample = new Date(Date.UTC(year, month - 1, 15, 12, 0, 0));
    return new Intl.DateTimeFormat(locale, { month: 'long', timeZone: 'UTC' }).format(sample);
  } catch {
    const months = [
      'January', 'February', 'March', 'April', 'May', 'June',
      'July', 'August', 'September', 'October', 'November', 'December',
    ];
    return months[Math.max(0, Math.min(11, month - 1))];
  }
}

function partsAsUtcMs(p: {
  year: number;
  month: number;
  day: number;
  hour: number;
  minute: number;
  second?: number;
}): number {
  return Date.UTC(p.year, p.month - 1, p.day, p.hour, p.minute, p.second || 0);
}

function getZoneOffsetMs(instantMs: number, timeZone: string): number {
  const parts = getTimeZoneParts(instantMs, timeZone);
  return partsAsUtcMs(parts) - instantMs;
}

export function resolveLocalWallClockInstant(
  date: LocalCalendarDate,
  hour: number,
  minute: number,
  timeZone: string
): ResolvedReminderTime {
  const targetUtcAsLocal = Date.UTC(date.year, date.month - 1, date.day, hour, minute, 0);

  const offsetBefore = getZoneOffsetMs(targetUtcAsLocal - 3600000 * 14, timeZone);
  const offsetAfter = getZoneOffsetMs(targetUtcAsLocal + 3600000 * 14, timeZone);

  const candidateA = targetUtcAsLocal - offsetBefore;
  const candidateB = targetUtcAsLocal - offsetAfter;

  const matchesTarget = (instantMs: number) => {
    const p = getTimeZoneParts(instantMs, timeZone);
    return (
      p.year === date.year &&
      p.month === date.month &&
      p.day === date.day &&
      p.hour === hour &&
      p.minute === minute
    );
  };

  const aMatches = matchesTarget(candidateA);
  const bMatches = matchesTarget(candidateB);

  if (aMatches && bMatches) {
    const chosen = Math.min(candidateA, candidateB);
    const isFold = candidateA !== candidateB;
    const p = getTimeZoneParts(chosen, timeZone);
    return {
      fireAtMs: chosen,
      localDateKey: toDateKey({ year: p.year, month: p.month, day: p.day }),
      localTimeLabel: formatTime24(p.hour, p.minute),
      adjustedFromPreferred: isFold,
      adjustmentReason: isFold ? 'dst_fold' : undefined,
    };
  }

  if (aMatches) {
    const p = getTimeZoneParts(candidateA, timeZone);
    return {
      fireAtMs: candidateA,
      localDateKey: toDateKey({ year: p.year, month: p.month, day: p.day }),
      localTimeLabel: formatTime24(p.hour, p.minute),
      adjustedFromPreferred: false,
    };
  }

  if (bMatches) {
    const p = getTimeZoneParts(candidateB, timeZone);
    return {
      fireAtMs: candidateB,
      localDateKey: toDateKey({ year: p.year, month: p.month, day: p.day }),
      localTimeLabel: formatTime24(p.hour, p.minute),
      adjustedFromPreferred: false,
    };
  }

  const startSearch = Math.min(candidateA, candidateB);
  const endSearch = Math.max(candidateA, candidateB) + 3600000 * 3;
  let low = startSearch;
  let high = endSearch;
  while (low < high) {
    const mid = Math.floor((low + high) / 2);
    const p = getTimeZoneParts(mid, timeZone);
    const midKey = partsAsUtcMs({ year: p.year, month: p.month, day: p.day, hour: p.hour, minute: p.minute });
    if (midKey < targetUtcAsLocal) {
      low = mid + 60000;
    } else {
      high = mid;
    }
  }
  const rounded = Math.ceil(low / 60000) * 60000;
  const resolvedParts = getTimeZoneParts(rounded, timeZone);
  return {
    fireAtMs: rounded,
    localDateKey: toDateKey({ year: resolvedParts.year, month: resolvedParts.month, day: resolvedParts.day }),
    localTimeLabel: formatTime24(resolvedParts.hour, resolvedParts.minute),
    adjustedFromPreferred: true,
    adjustmentReason: 'dst_gap',
  };
}

export function resolveWithCutoff(
  date: LocalCalendarDate,
  preferredTime: string,
  cutoffDate: LocalCalendarDate,
  cutoffTime: string | undefined,
  timeZone: string,
  nowMs: number
): ResolvedReminderTime | null {
  const { hour, minute } = parseTimeString(preferredTime);
  const preferred = resolveLocalWallClockInstant(date, hour, minute, timeZone);

  if (!cutoffTime || !isValidTimeString(cutoffTime)) {
    return preferred;
  }

  const { hour: cutH, minute: cutM } = parseTimeString(cutoffTime);
  const cutoff = resolveLocalWallClockInstant(cutoffDate, cutH, cutM, timeZone);

  if (preferred.fireAtMs < cutoff.fireAtMs) {
    return preferred;
  }

  const oneHourBefore = cutoff.fireAtMs - 3600000;
  const fifteenMinBefore = cutoff.fireAtMs - 900000;
  let candidateMs: number | null = null;

  if (oneHourBefore > nowMs) {
    candidateMs = oneHourBefore;
  } else if (fifteenMinBefore > nowMs) {
    candidateMs = fifteenMinBefore;
  } else if (cutoff.fireAtMs - 60000 > nowMs) {
    candidateMs = cutoff.fireAtMs - 60000;
  }

  if (candidateMs === null || candidateMs >= cutoff.fireAtMs) {
    return null;
  }

  const p = getTimeZoneParts(candidateMs, timeZone);
  return {
    fireAtMs: candidateMs,
    localDateKey: toDateKey({ year: p.year, month: p.month, day: p.day }),
    localTimeLabel: formatTime24(p.hour, p.minute),
    adjustedFromPreferred: true,
    adjustmentReason: 'cutoff_earlier',
  };
}

export function advanceCycleDate(
  current: LocalCalendarDate,
  cycle: 'monthly' | 'yearly' | 'weekly' | 'custom',
  anchorDay: number,
  customDays?: number
): LocalCalendarDate {
  if (cycle === 'weekly') {
    return addCalendarDays(current, 7);
  }
  if (cycle === 'monthly') {
    return addCalendarMonths(current, 1, anchorDay);
  }
  if (cycle === 'yearly') {
    return addCalendarYears(current, 1, anchorDay);
  }
  const days = customDays && Number.isFinite(customDays) && customDays >= 1 ? Math.round(customDays) : 30;
  return addCalendarDays(current, days);
}

export function calculateNextCycleIso(
  currentDateStr: string,
  cycle: 'monthly' | 'yearly' | 'weekly' | 'custom',
  options?: { anchorDay?: number; customCycleDays?: number; timeZone?: string }
): string {
  const tz = options?.timeZone || getDeviceTimeZone();
  const parsed = parseToLocalCalendarDate(currentDateStr, tz);
  if (!parsed) {
    const fallback = addCalendarDays(getCalendarDateFromMs(Date.now(), tz), 30);
    return toDateKey(fallback);
  }
  const anchor = options?.anchorDay && options.anchorDay >= 1 && options.anchorDay <= 31
    ? options.anchorDay
    : parsed.day;
  const next = advanceCycleDate(parsed, cycle, anchor, options?.customCycleDays);
  return toDateKey(next);
}

export function getDeviceTimeZone(): string {
  try {
    const tz = Intl.DateTimeFormat().resolvedOptions().timeZone;
    if (tz && typeof tz === 'string') return tz;
  } catch {}
  return 'UTC';
}

export function getDeviceLocale(): string {
  try {
    const loc = Intl.DateTimeFormat().resolvedOptions().locale;
    if (loc && typeof loc === 'string') return loc;
  } catch {}
  return 'en-IN';
}
