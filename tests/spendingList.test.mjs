import assert from 'node:assert/strict';
import test from 'node:test';
import { spendingList } from '../.tmp-test/utils/spendingList.js';

const now = new Date(2027, 0, 1, 12);
const all = { query: '', category: null };
const convert = (value, currency) => currency === 'USD' ? value * 80 : value;
const expense = (hour, title, category, amount, currency = 'INR', notes) => ({
  spentAt: new Date(2027, 0, 1, hour).toISOString(), title, category, amount, currency, notes,
});
const entries = [
  expense(12, 'Coffee', 'Food', 120),
  expense(9, 'Bus', 'Travel', 35, 'INR', 'Morning ride'),
  expense(-1, 'Dinner', 'Food', 10, 'USD'),
];

test('date headings are attached only to the first visible item of each local day', () => {
  const { rows, total } = spendingList(entries, convert, all, now);
  assert.deepEqual(rows.map(row => row.day?.label), ['Today', undefined, 'Yesterday']);
  assert.equal(rows[0].day.total, 155);
  assert.equal(rows[2].day.total, 800);
  assert.equal(total, 955);
});

test('search, notes and category filters apply before daily and overall totals', () => {
  const result = spendingList(entries, convert, { query: ' RIDE ', category: 'travel' }, now);
  assert.equal(result.rows.length, 1);
  assert.equal(result.rows[0].entry.title, 'Bus');
  assert.deepEqual(result.rows[0].day, { label: 'Today', total: 35, count: 1 });
  assert.equal(result.total, 35);
  assert.deepEqual(spendingList(entries, convert, { query: 'ride', category: 'Food' }, now), { rows: [], total: 0 });
  assert.equal(spendingList(entries, convert, undefined, now).rows.length, entries.length);
});

test('overview caps cards but keeps the complete daily amount on its last visible day', () => {
  const many = [...Array(9).fill(entries[0]), ...Array(3).fill(entries[2]), expense(-30, 'Older', 'Travel', 10)];
  const recent = spendingList(many, convert, undefined, now);
  assert.equal(recent.rows.length, 10);
  assert.equal(recent.rows[9].day.total, 2400);
  assert.equal(recent.rows[9].day.count, 3);
  assert.equal(spendingList(many, convert, all, now).rows.length, 13);
});
