export const MONTHS = [
  'January', 'February', 'March', 'April', 'May', 'June',
  'July', 'August', 'September', 'October', 'November', 'December',
];
export const WEEKDAYS = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];
export const WEEK_OFFSETS = { sunday: 0, monday: 1, saturday: 6 };
export const CALENDAR_SWIPE = { capture: 9, distance: 42, velocity: 0.55, travel: 64 };
export const YEARS_PER_PAGE = 12;
export const DATE_SHORTCUTS = [
  { label: 'Today', offset: 0 },
  { label: 'Yesterday', offset: -1 },
  { label: 'Tomorrow', offset: 1 },
  { label: '+7 days', offset: 7 },
  { label: '+30 days', offset: 30 },
  { label: 'Month end', offset: null },
];
