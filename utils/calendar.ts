import { CALENDAR_SWIPE, DATE_SHORTCUTS, WEEK_OFFSETS, YEARS_PER_PAGE } from '../constants/calendar';

export type CalendarView = 'days' | 'months' | 'years';

export function dayKey(date: Date) {
  return new Date(date.getFullYear(), date.getMonth(), date.getDate()).getTime();
}

export function shiftDay(date: Date, offset: number) {
  return new Date(date.getFullYear(), date.getMonth(), date.getDate() + offset);
}

export function monthStart(date: Date, offset = 0) {
  return new Date(date.getFullYear(), date.getMonth() + offset, 1);
}

export function calendarRange(min?: Date, max?: Date) {
  const start = min && Number.isFinite(min.getTime()) ? dayKey(min) : -Infinity;
  const end = max && Number.isFinite(max.getTime()) ? dayKey(max) : Infinity;
  const includes = (date: Date) => dayKey(date) >= start && dayKey(date) <= end;
  const overlaps = (first: Date, months: number) =>
    monthStart(first).getTime() <= end && monthStart(first, months).getTime() > start && start <= end;
  const clamp = (date: Date) => {
    const valid = Number.isFinite(date.getTime()) ? date : new Date();
    if (min && dayKey(valid) <= start && valid < min) return new Date(min);
    if (max && dayKey(valid) >= end && valid > max) return new Date(max);
    return new Date(valid);
  };
  return { includes, overlaps, clamp, valid: start <= end };
}

export function monthGrid(month: Date, weekStart: keyof typeof WEEK_OFFSETS) {
  const first = monthStart(month);
  const leading = (first.getDay() + 7 - (WEEK_OFFSETS[weekStart] ?? WEEK_OFFSETS.monday)) % 7;
  return Array.from({ length: 42 }, (_, i) => shiftDay(first, i - leading));
}

export function calendarShortcuts(today: Date, range: ReturnType<typeof calendarRange>) {
  const seen = new Set<number>();
  return DATE_SHORTCUTS.map(({ label, offset }) => ({
    label,
    date: offset === null ? shiftDay(monthStart(today, 1), -1) : shiftDay(today, offset),
  })).filter(({ date }) => {
    const stamp = dayKey(date);
    if (!range.includes(date) || seen.has(stamp)) return false;
    seen.add(stamp);
    return true;
  });
}

export function calendarPage(cursor: Date, view: CalendarView) {
  if (view === 'days') return { first: monthStart(cursor), months: 1 };
  const years = view === 'months' ? 1 : YEARS_PER_PAGE;
  return { first: new Date(Math.floor(cursor.getFullYear() / years) * years, 0, 1), months: years * 12 };
}

export function swipeDirection(dx: number, dy: number, vx: number) {
  if (Math.abs(dx) < CALENDAR_SWIPE.capture || Math.abs(dx) < Math.abs(dy) * 1.4) return 0;
  if (Math.abs(dx) < CALENDAR_SWIPE.distance && Math.abs(vx) < CALENDAR_SWIPE.velocity) return 0;
  return dx < 0 ? 1 : -1;
}
