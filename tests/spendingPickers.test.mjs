import assert from 'node:assert/strict';
import test from 'node:test';
import { calendarPage, calendarRange, calendarShortcuts, dayKey, monthGrid, monthStart, shiftDay, swipeDirection } from '../.tmp-test/utils/calendar.js';
import { matchesCategory, parseCategoryColor, recentCategories, suggestCategoryStyle } from '../.tmp-test/utils/categoryPicker.js';
import { COLOR_PALETTE, DEFAULT_SPENDING_CATEGORIES } from '../.tmp-test/constants/categories.js';

test('week preferences align the first column and preserve leap day', () => {
  for (const [start, day] of [['saturday', 6], ['sunday', 0], ['monday', 1]]) {
    const grid = monthGrid(new Date(2024, 1, 27), start);
    assert.equal(grid[0].getDay(), day);
    assert.equal(grid.filter(d => d.getMonth() === 1).length, 29);
    assert.equal(grid.at(-1).getMonth(), 2);
    assert.equal(new Set(grid.map(dayKey)).size, grid.length);
  }
});

test('bounds include local dates and clamp time without mutating either input', () => {
  const min = new Date(2026, 11, 31, 17);
  const max = new Date(2027, 0, 2, 9);
  const range = calendarRange(min, max);
  assert.ok(range.includes(new Date(2026, 11, 31, 0)));
  assert.equal(range.clamp(new Date(2026, 11, 31, 0)).getTime(), min.getTime());
  assert.equal(range.clamp(new Date(2027, 0, 3)).getTime(), max.getTime());
  assert.notEqual(range.clamp(max), max);
  assert.ok(!range.includes(shiftDay(min, -1)));
  assert.ok(!range.overlaps(new Date(2027, 1, 1), 1));
  assert.ok(range.overlaps(new Date(2027, 0, 1), 12));
  assert.equal(calendarRange(max, min).valid, false);
  assert.equal(dayKey(shiftDay(min, 1)), dayKey(new Date(2027, 0, 1)));
});

test('month and year navigation never overflows a short month', () => {
  const end = new Date(2024, 0, 31);
  assert.equal(monthStart(end, 1).getMonth(), 1);
  assert.equal(monthStart(end, -1).getFullYear(), 2023);
  const page = calendarPage(end, 'years');
  assert.ok(page.first <= end && end < monthStart(page.first, page.months));
  assert.equal(calendarPage(end, 'months').months, 12);
  assert.equal(end.getDate(), 31);
});

test('shortcuts respect limits and omit duplicate month ends', () => {
  const today = new Date(2024, 1, 29);
  const past = calendarShortcuts(today, calendarRange(undefined, today));
  assert.deepEqual(past.map(item => item.label), ['Today', 'Yesterday']);
  const future = calendarShortcuts(today, calendarRange(shiftDay(today, 1)));
  assert.deepEqual(future.map(item => item.label), ['Tomorrow', '+7 days', '+30 days']);
});

test('calendar swipe ignores taps and vertical scrolling', () => {
  assert.equal(swipeDirection(5, 0, 1), 0);
  assert.equal(swipeDirection(55, 75, 1), 0);
  assert.equal(swipeDirection(-65, 5, 0.1), 1);
  assert.equal(swipeDirection(23, 2, 1), -1);
});

test('custom colors accept the full RGB range and reject malformed input', () => {
  assert.equal(parseCategoryColor('000000'), '#000000');
  assert.equal(parseCategoryColor(' #ffffff '), '#FFFFFF');
  assert.equal(parseCategoryColor('#FFFFFG'), null);
  assert.equal(parseCategoryColor('#fff'), null);
  assert.equal(new Set(COLOR_PALETTE.map(parseCategoryColor)).size, 64);
  assert.ok(COLOR_PALETTE.every(parseCategoryColor));
});

test('suggestions use phrases and whole words, respect chosen groups and support keyword search', () => {
  assert.equal(suggestCategoryStyle('Coffee breaks').icon, 'cafe-outline');
  assert.equal(suggestCategoryStyle('Pet food').icon, 'paw-outline');
  assert.equal(suggestCategoryStyle('Gym fees').icon, 'barbell-outline');
  assert.equal(suggestCategoryStyle('Wi-Fi').icon, 'wifi-outline');
  assert.equal(suggestCategoryStyle('Education').group, 'Education & Work');
  assert.equal(suggestCategoryStyle('Laptop').group, 'Tech & Gadgets');
  assert.equal(suggestCategoryStyle('Lunch', 'Transportation').group, 'Transportation');
  assert.ok(matchesCategory(DEFAULT_SPENDING_CATEGORIES[0], 'dinner'));
});

test('recent choices preserve newest first order, ignore removed names and collapse duplicates', () => {
  const entries = ['Fuel & Gas', 'Removed', 'Food', 'food', 'Travel', 'Pets', 'Health'].map(category => ({ category }));
  assert.deepEqual(recentCategories(entries, DEFAULT_SPENDING_CATEGORIES).map(item => item.name),
    ['Fuel & Gas', 'Food', 'Travel', 'Pets']);
});
