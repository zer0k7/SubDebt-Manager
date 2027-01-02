import {
  CATEGORY_FALLBACK, CATEGORY_RECENT_LIMIT, CategoryDefinition, CategoryIconItem,
  DEFAULT_SPENDING_CATEGORIES, EXTENDED_CATEGORY_ICONS,
} from '../constants/categories';

const normalize = (value: string) => value.toLowerCase().trim().replace(/[-_]+/g, ' ').replace(/\s+/g, ' ');

export function parseCategoryColor(text: string) {
  const hex = text.trim().replace(/^#/, '');
  return /^[0-9a-f]{6}$/i.test(hex) ? '#' + hex.toUpperCase() : null;
}

const icons = new Map(EXTENDED_CATEGORY_ICONS.map(item => [item.name, item]));

export function iconLabel(icon: string) {
  return icon.replace(/-outline$/, '').replace(/-/g, ' ');
}

export function matchesIcon(icon: string, search: string) {
  const query = normalize(search);
  return !query || iconLabel(icon).includes(query) ||
    !!icons.get(icon)?.keywords.some(keyword => keyword.includes(query));
}

export function matchesCategory(item: CategoryDefinition, search: string) {
  const query = normalize(search);
  return normalize(item.name).includes(query) || normalize(item.group || '').includes(query) ||
    matchesIcon(item.icon, query);
}

function matchScore(item: CategoryIconItem, query: string) {
  const words = query.split(' ').map(word => word.length > 3 ? word.replace(/s$/, '') : word);
  let score = 0;
  for (const key of [...item.keywords, iconLabel(item.name)]) {
    if (key === query) return 1000;
    if ((' ' + query + ' ').includes(' ' + key + ' ')) score += 30 + key.length;
    else if (words.includes(key)) score += 20 + key.length;
    else if (query.length >= 3 && key.startsWith(query)) score += 5;
  }
  return score;
}

export function suggestCategoryStyle(name: string, chosenGroup?: string) {
  const query = normalize(name);
  const exact = DEFAULT_SPENDING_CATEGORIES.find(item => normalize(item.name) === query);
  const ranked = EXTENDED_CATEGORY_ICONS.map(item => ({
    item,
    score: query ? matchScore(item, query) : 0,
  })).sort((a, b) => b.score - a.score);
  const best = ranked[0]?.score ? ranked[0].item : undefined;
  const group = chosenGroup || exact?.group || best?.group || CATEGORY_FALLBACK.group;
  const groupIcons = ranked.filter(row => row.item.group === group).map(row => row.item.name);
  const fallbackIcon = group === CATEGORY_FALLBACK.group ? CATEGORY_FALLBACK.icon : groupIcons[0];
  const icon = (exact?.group === group && exact.icon) || (best?.group === group && best.name) ||
    fallbackIcon || CATEGORY_FALLBACK.icon;
  const color = DEFAULT_SPENDING_CATEGORIES.find(item => item.icon === icon)?.color ??
    DEFAULT_SPENDING_CATEGORIES.find(item => item.group === group)?.color ?? CATEGORY_FALLBACK.color;
  return { icon, color, group, recommendations: Array.from(new Set([icon, ...groupIcons])) };
}

export function recentCategories(entries: readonly { category: string }[], available: CategoryDefinition[]) {
  const choices = new Map(available.map(item => [item.name.toLowerCase(), item]));
  const recent: CategoryDefinition[] = [];
  for (const entry of entries) {
    const key = entry.category?.toLowerCase();
    const match = choices.get(key);
    if (match) {
      recent.push(match);
      choices.delete(key);
    }
    if (recent.length === CATEGORY_RECENT_LIMIT) break;
  }
  return recent;
}
