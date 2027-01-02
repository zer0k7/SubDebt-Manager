import { RECENT_SPENDING_LIMIT } from '../constants/spendingList';
import { dayKey, shiftDay } from './calendar';

interface ListEntry {
  title: string;
  category: string;
  spentAt: string;
  currency: string;
  amount: number;
  notes?: string;
}

export interface SpendingDay {
  label: string;
  total: number;
  count: number;
}

export function spendingList<T extends ListEntry>(
  entries: readonly T[],
  convert: (amount: number, currency: string) => number,
  filters?: { query: string; category: string | null },
  now = new Date()
) {
  const query = filters?.query.trim().toLowerCase();
  const category = filters?.category?.toLowerCase();
  const rows: { entry: T; day?: SpendingDay }[] = [];
  const today = dayKey(now);
  const yesterday = dayKey(shiftDay(now, -1));
  let previous: number | undefined;
  let day: SpendingDay | undefined;
  let total = 0;

  for (const entry of entries) {
    if (category && entry.category.toLowerCase() !== category) continue;
    if (query && ![entry.title, entry.category, entry.notes].some(text => text?.toLowerCase().includes(query))) continue;

    const date = new Date(entry.spentAt);
    const key = dayKey(date);
    const first = previous !== key;
    if (!filters && first && rows.length >= RECENT_SPENDING_LIMIT) break;
    if (first || !day) {
      const label = key === today ? 'Today' : key === yesterday ? 'Yesterday' :
        date.toLocaleDateString('en-IN', {
          day: 'numeric', month: 'short', weekday: 'short',
          year: date.getFullYear() === now.getFullYear() ? undefined : 'numeric',
        });
      day = { label, total: 0, count: 0 };
      previous = key;
    }
    const amount = convert(entry.amount, entry.currency);
    day.total += amount;
    day.count++;
    if (!filters && rows.length >= RECENT_SPENDING_LIMIT) continue;
    total += amount;
    rows.push({ entry, day: first ? day : undefined });
  }
  return { rows, total };
}
